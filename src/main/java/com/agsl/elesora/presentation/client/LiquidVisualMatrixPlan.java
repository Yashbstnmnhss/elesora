package com.agsl.elesora.presentation.client;

import java.util.ArrayList;
import java.util.List;

final class LiquidVisualMatrixPlan {
    enum Angle {
        TOP("top", 90.0F, 0.0F),
        OBLIQUE("oblique", 45.0F, 135.0F),
        INSIDE("inside", 0.0F, 135.0F),
        SIDE("side", 0.0F, 0.0F),
        GRAZING("grazing", 10.0F, 180.0F);

        private final String id;
        private final float xRot;
        private final float yRot;

        Angle(String id, float xRot, float yRot) {
            this.id = id;
            this.xRot = xRot;
            this.yRot = yRot;
        }

        String id() {
            return id;
        }

        float xRot() {
            return xRot;
        }

        float yRot() {
            return yRot;
        }
    }

    enum Sample {
        A_IMMISCIBLE("a"),
        B_CHAIN("b"),
        C_LOW_VOLUME("c"),
        D_STAIRS("d"),
        E_MIXED("e");

        private final String id;

        Sample(String id) {
            this.id = id;
        }

        String id() {
            return id;
        }
    }

    enum Case {
        SETTLED("settled"),
        BREAK("break"),
        FLOW("flow"),
        NATURAL("natural");

        private final String id;

        Case(String id) {
            this.id = id;
        }

        String id() {
            return id;
        }
    }

    record Capture(Sample sample, Case caseName, Angle angle) {
        String file() {
            return "vis_" + sample.id() + "_" + caseName.id() + "_" + angle.id() + ".png";
        }
    }

    record Species(String formula, double moles) {
    }

    record Layer(String tint, double volume) {
    }

    record CellView(int x, int y, int z, String block, double volume, double temperature,
                    List<Species> species, List<Layer> layers) {
    }

    record Entry(String file, String sample, String caseName, String angle,
                 double x, double y, double z, float xRot, float yRot,
                 long tick, long clientTick, List<CellView> cells) {
    }

    private static final List<Capture> CAPTURES = List.of(
            new Capture(Sample.A_IMMISCIBLE, Case.SETTLED, Angle.TOP),
            new Capture(Sample.A_IMMISCIBLE, Case.SETTLED, Angle.OBLIQUE),
            new Capture(Sample.A_IMMISCIBLE, Case.BREAK, Angle.OBLIQUE),
            new Capture(Sample.A_IMMISCIBLE, Case.FLOW, Angle.OBLIQUE),
            new Capture(Sample.B_CHAIN, Case.SETTLED, Angle.OBLIQUE),
            new Capture(Sample.B_CHAIN, Case.SETTLED, Angle.INSIDE),
            new Capture(Sample.B_CHAIN, Case.NATURAL, Angle.OBLIQUE),
            new Capture(Sample.C_LOW_VOLUME, Case.SETTLED, Angle.SIDE),
            new Capture(Sample.C_LOW_VOLUME, Case.SETTLED, Angle.GRAZING),
            new Capture(Sample.D_STAIRS, Case.SETTLED, Angle.OBLIQUE),
            new Capture(Sample.E_MIXED, Case.SETTLED, Angle.TOP),
            new Capture(Sample.E_MIXED, Case.SETTLED, Angle.OBLIQUE),
            new Capture(Sample.E_MIXED, Case.BREAK, Angle.OBLIQUE)
    );

    private LiquidVisualMatrixPlan() {
    }

    static List<Capture> captures() {
        return CAPTURES;
    }

    static String manifest(String world, long worldSeed, long elementSeed, List<Entry> entries) {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"matrix\": \"elesora-liquid-visual\",\n");
        json.append("  \"world\": \"").append(escape(world)).append("\",\n");
        json.append("  \"worldSeed\": ").append(worldSeed).append(",\n");
        json.append("  \"elementSeed\": ").append(elementSeed).append(",\n");
        json.append("  \"entries\": [");
        for (int index = 0; index < entries.size(); index++) {
            json.append(index == 0 ? "\n" : ",\n");
            json.append(entryJson(entries.get(index), "    "));
        }
        json.append(entries.isEmpty() ? "]\n" : "\n  ]\n");
        json.append("}\n");
        return json.toString();
    }

    static String entryJson(Entry entry, String indent) {
        StringBuilder json = new StringBuilder();
        String field = indent + "  ";
        json.append(indent).append("{\n");
        json.append(field).append("\"file\": \"").append(escape(entry.file())).append("\",\n");
        json.append(field).append("\"sample\": \"").append(escape(entry.sample())).append("\",\n");
        json.append(field).append("\"case\": \"").append(escape(entry.caseName())).append("\",\n");
        json.append(field).append("\"angle\": \"").append(escape(entry.angle())).append("\",\n");
        json.append(field).append("\"player\": {\"x\": ").append(number(entry.x()))
                .append(", \"y\": ").append(number(entry.y()))
                .append(", \"z\": ").append(number(entry.z()))
                .append(", \"xRot\": ").append(number(entry.xRot()))
                .append(", \"yRot\": ").append(number(entry.yRot())).append("},\n");
        json.append(field).append("\"tick\": ").append(entry.tick()).append(",\n");
        json.append(field).append("\"clientTick\": ").append(entry.clientTick()).append(",\n");
        json.append(field).append("\"cells\": [");
        List<CellView> cells = entry.cells();
        for (int index = 0; index < cells.size(); index++) {
            json.append(index == 0 ? "\n" : ",\n");
            json.append(cellJson(cells.get(index), field + "  "));
        }
        json.append(cells.isEmpty() ? "]\n" : "\n" + field + "]\n");
        json.append(indent).append('}');
        return json.toString();
    }

    private static String cellJson(CellView cell, String indent) {
        StringBuilder json = new StringBuilder();
        json.append(indent).append("{\"pos\": [").append(cell.x()).append(", ")
                .append(cell.y()).append(", ").append(cell.z()).append("]")
                .append(", \"block\": \"").append(escape(cell.block())).append('"')
                .append(", \"volume\": ").append(number(cell.volume()))
                .append(", \"temperature\": ").append(number(cell.temperature()))
                .append(", \"species\": [");
        for (int index = 0; index < cell.species().size(); index++) {
            Species species = cell.species().get(index);
            if (index > 0) {
                json.append(", ");
            }
            json.append("{\"formula\": \"").append(escape(species.formula()))
                    .append("\", \"moles\": ").append(number(species.moles())).append('}');
        }
        json.append("], \"layers\": [");
        for (int index = 0; index < cell.layers().size(); index++) {
            Layer layer = cell.layers().get(index);
            if (index > 0) {
                json.append(", ");
            }
            json.append("{\"tint\": \"").append(escape(layer.tint()))
                    .append("\", \"volume\": ").append(number(layer.volume())).append('}');
        }
        json.append("]}");
        return json.toString();
    }

    static String number(double value) {
        double normalized = value == 0.0 ? 0.0 : value;
        if (normalized == Math.rint(normalized) && Math.abs(normalized) < 1.0e15) {
            return Long.toString((long) normalized);
        }
        String text = String.format(java.util.Locale.ROOT, "%.6f", normalized);
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && text.charAt(end - 1) == '.') {
            end--;
        }
        return text.substring(0, end);
    }

    static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            switch (value) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (value < 0x20) {
                        escaped.append(String.format(java.util.Locale.ROOT, "\\u%04x",
                                (int) value));
                    } else {
                        escaped.append(value);
                    }
                }
            }
        }
        return escaped.toString();
    }

    static List<String> files() {
        List<String> files = new ArrayList<>(CAPTURES.size());
        for (Capture capture : CAPTURES) {
            files.add(capture.file());
        }
        return List.copyOf(files);
    }
}
