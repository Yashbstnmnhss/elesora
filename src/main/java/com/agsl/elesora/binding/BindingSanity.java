package com.agsl.elesora.binding;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.resources.ResourceLocation;

public final class BindingSanity {
    public record Report(int findings, Map<String, Integer> categories, Path file) {
    }

    private BindingSanity() {
    }

    public static Report run(Path directory) {
        Path dump = directory.resolve("elesora").resolve("bind_dump.tsv");
        Path file = directory.resolve("elesora").resolve("bind_sanity.tsv");
        List<String> findings = new ArrayList<>();
        Map<String, Integer> categories = new TreeMap<>();
        if (!Files.exists(dump)) {
            return new Report(0, categories, file);
        }
        List<String[]> rows = read(dump);
        Map<String, List<String[]>> byFormula = new LinkedHashMap<>();
        for (String[] row : rows) {
            if (row.length < 12) {
                continue;
            }
            if (com.agsl.elesora.binding.domain.Domains.isExactMember(ResourceLocation.parse(row[1]))) {
                byFormula.computeIfAbsent(row[2], key -> new ArrayList<>()).add(row);
            }
        }
        for (String[] row : rows) {
            if (row.length < 12) {
                continue;
            }
            String id = row[1];
            String primitive = row[6];
            int elements = parseInt(row[3]);
            int slots = parseInt(row[9]);
            if (isSubstance(primitive) && elements > 3
                    && com.agsl.elesora.binding.domain.Domains.isExactMember(ResourceLocation.parse(id))) {
                add(findings, categories, "soup", id, row[2] + " elements=" + elements);
            }
            if ("COMPOSITE".equals(primitive) && slots >= 2 && row[10].isBlank()
                    && com.agsl.elesora.binding.domain.Domains.isExactMember(
                    ResourceLocation.parse(id))) {
                add(findings, categories, "thin_composite", id, row[2] + " slots=" + slots);
            }
            if (isBlockTab(row[0]) && !"SOLID".equals(row[5]) && !"OPAQUE".equals(primitive)) {
                add(findings, categories, "phase", id, row[2] + " phase=" + row[5] + " tab=" + row[0]);
            }
            if (com.agsl.elesora.binding.domain.Domains.isFormMember(ResourceLocation.parse(id))
                    && row.length > 16 && parseDouble(row[16]) <= 0.0) {
                add(findings, categories, "form_volume", id, row[2]);
            }
            if (row.length > 11 && row[11].contains("content_parts")) {
                add(findings, categories, "content_parts", id, row[2]);
            }
        }
        for (Map.Entry<String, List<String[]>> entry : byFormula.entrySet()) {
            if (entry.getValue().size() < 4) {
                continue;
            }
            Map<String, Integer> tabs = new TreeMap<>();
            Map<String, Integer> roots = new TreeMap<>();
            for (String[] row : entry.getValue()) {
                tabs.merge(row[0], 1, Integer::sum);
                if (!"-".equals(row[7])) {
                    roots.merge(row[7], 1, Integer::sum);
                }
            }
            if (tabs.size() < 2 || roots.size() < 2) {
                continue;
            }
            String detail = entry.getKey() + " n=" + entry.getValue().size() + " tabs=" + tabs.keySet()
                    + " roots=" + roots.keySet();
            add(findings, categories, "degeneracy", entry.getValue().getFirst()[1], detail);
        }
        for (String[] row : rows) {
            if (row.length < 5) {
                continue;
            }
            if (row.length > 11 && row[11].contains("opaque")) {
                continue;
            }
            double mass = parseDouble(row[4]);
            if (mass <= 0.0 || mass > 10000.0) {
                add(findings, categories, "mass_invalid", row[1], row[2] + " mass=" + mass);
            }
        }
        List<String> lines = new ArrayList<>();
        lines.add("category\tid\tdetail");
        lines.addAll(findings);
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines);
        } catch (IOException error) {
            throw new RuntimeException(error);
        }
        return new Report(findings.size(), categories, file);
    }

    public static List<String> preview(Path file, int limit) {
        try {
            List<String> lines = Files.readAllLines(file);
            return lines.size() <= 1 ? List.of() : lines.subList(1, Math.min(lines.size(), limit + 1));
        } catch (IOException error) {
            return List.of();
        }
    }

    private static List<String[]> read(Path dump) {
        List<String[]> rows = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(dump);
            for (int i = 1; i < lines.size(); i++) {
                rows.add(lines.get(i).split("\t", -1));
            }
        } catch (IOException error) {
            return rows;
        }
        return rows;
    }

    private static void add(List<String> findings, Map<String, Integer> categories,
                            String category, String id, String detail) {
        findings.add(category + "\t" + id + "\t" + detail);
        categories.merge(category, 1, Integer::sum);
    }

    private static boolean isSubstance(String primitive) {
        return "SUBSTANCE".equals(primitive) || "EXTRACT".equals(primitive) || "FORM".equals(primitive);
    }

    private static boolean isBlockTab(String tab) {
        return "building_blocks".equals(tab) || "natural_blocks".equals(tab)
                || "colored_blocks".equals(tab) || "functional_blocks".equals(tab)
                || "redstone_blocks".equals(tab);
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private static double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException error) {
            return 0.0;
        }
    }
}
