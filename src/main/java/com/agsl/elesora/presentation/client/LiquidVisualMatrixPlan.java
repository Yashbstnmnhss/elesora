package com.agsl.elesora.presentation.client;

import java.util.ArrayList;
import java.util.Locale;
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

    enum Variant {
        ELESORA("elesora", ""),
        VANILLA("water", "_water");

        private final String id;
        private final String suffix;

        Variant(String id, String suffix) {
            this.id = id;
            this.suffix = suffix;
        }

        String id() {
            return id;
        }

        String suffix() {
            return suffix;
        }

        boolean control() {
            return this == VANILLA;
        }
    }

    enum Sample {
        A_IMMISCIBLE("a", false),
        B_CHAIN("b", false),
        C_LOW_VOLUME("c", false),
        D_STAIRS("d", false),
        E_MIXED("e", false),
        STAIRS("stairs", true),
        SLAB("slab", true),
        FENCE("fence", true),
        WALL("wall", true),
        PANE("pane", true),
        TRAPDOOR_CLOSED("trapdoor_closed", true),
        TRAPDOOR_OPEN("trapdoor_open", true),
        DOOR_OPEN("door_open", true),
        CARPET("carpet", true),
        AIR("air", true),
        SOLID("solid", true);

        private final String id;
        private final boolean extreme;

        Sample(String id, boolean extreme) {
            this.id = id;
            this.extreme = extreme;
        }

        String id() {
            return id;
        }

        boolean extreme() {
            return extreme;
        }
    }

    enum Case {
        SETTLED("settled"),
        BREAK("break"),
        FLOW("flow"),
        NATURAL("natural"),
        PLACE("place");

        private final String id;

        Case(String id) {
            this.id = id;
        }

        String id() {
            return id;
        }
    }

    record Capture(Sample sample, Case caseName, Angle angle, Variant variant,
                   int tickOffset, boolean sequence) {
        Capture(Sample sample, Case caseName, Angle angle) {
            this(sample, caseName, angle, Variant.ELESORA, 0, false);
        }

        Capture(Sample sample, Case caseName, Angle angle, int tickOffset,
                boolean sequence) {
            this(sample, caseName, angle, Variant.ELESORA, tickOffset, sequence);
        }

        String file() {
            String base = "vis_" + sample.id() + "_" + caseName.id() + "_" + angle.id();
            if (sequence) {
                base += "_t" + tickOffset;
            }
            return base + variant.suffix() + ".png";
        }
    }

    record Species(String formula, double moles) {
    }

    record Layer(String tint, double volume, double moles) {
    }

    record CellView(int x, int y, int z, String block, double volume, double temperature,
                    List<Species> species, List<Layer> layers) {
    }

    record CellState(String formula, double volume, double temperature) {
        static final CellState EMPTY = new CellState("", 0.0, 0.0);
    }

    record Assertion(String name, String expected, String actual, boolean pass,
                     boolean skipped) {
    }

    record Delta(double volume, double moles, int layers) {
        static final Delta ZERO = new Delta(0.0, 0.0, 0);
    }

    record Entry(String file, String sample, String caseName, String angle,
                 String variant, int tickOffset,
                 double x, double y, double z, float xRot, float yRot,
                 long tick, long clientTick, String blockBefore, String blockAfter,
                 String holderBefore, String holderAfter, String fluidAfter,
                 int fluidAmount, CellState cellBefore, CellState cellAfter, Delta delta,
                 List<Assertion> assertions, String anomaly, List<CellView> cells) {
    }

    record SeriesPoint(int tickOffset, double volume, double moles, int layers) {
    }

    record CaseSummary(String caseKey, int ticks, int passed, int failed, int skipped,
                       double maxDeltaVolume, double maxDeltaMoles, int anomalies,
                       List<SeriesPoint> series) {
    }

    private record Plan(List<Capture> captures, boolean bounded) {
    }

    static final List<Sample> EXTREMES = List.of(
            Sample.STAIRS, Sample.SLAB, Sample.FENCE, Sample.WALL, Sample.PANE,
            Sample.TRAPDOOR_CLOSED, Sample.TRAPDOOR_OPEN, Sample.DOOR_OPEN,
            Sample.CARPET, Sample.AIR, Sample.SOLID);

    static final List<Sample> EXTREME_SETTLED = List.of(
            Sample.STAIRS, Sample.SLAB, Sample.FENCE, Sample.PANE,
            Sample.TRAPDOOR_OPEN, Sample.CARPET);

    static final List<Sample> LAYERED = List.of(
            Sample.A_IMMISCIBLE, Sample.B_CHAIN, Sample.E_MIXED);

    static final List<Sample> EXTREME_PLACE = List.of(
            Sample.STAIRS, Sample.SLAB, Sample.FENCE, Sample.WALL,
            Sample.PANE, Sample.TRAPDOOR_CLOSED);

    static final int MAX_CAPTURES = 400;
    static final int FULL_BREAK_TICKS = 8;
    static final int BOUNDED_BREAK_TICKS = 6;

    private static final List<Capture> CURATED = List.of(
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

    private static final Plan PLAN = plan();

    private LiquidVisualMatrixPlan() {
    }

    static List<Capture> captures() {
        return PLAN.captures();
    }

    static boolean bounded() {
        return PLAN.bounded();
    }

    private static Plan plan() {
        List<Capture> full = build(FULL_BREAK_TICKS);
        if (full.size() <= MAX_CAPTURES) {
            return new Plan(List.copyOf(full), false);
        }
        return new Plan(List.copyOf(build(BOUNDED_BREAK_TICKS)), true);
    }

    private static List<Capture> build(int ticks) {
        List<Capture> captures = new ArrayList<>(CURATED);
        sequences(captures, EXTREMES, Case.BREAK, ticks);
        sequences(captures, EXTREME_SETTLED, Case.SETTLED, ticks);
        sequences(captures, LAYERED, Case.SETTLED, ticks);
        sequences(captures, EXTREME_PLACE, Case.PLACE, ticks);
        return captures;
    }

    private static void sequences(List<Capture> captures, List<Sample> samples, Case caseName,
                                  int ticks) {
        for (Sample sample : samples) {
            for (Variant variant : Variant.values()) {
                for (int offset = 0; offset <= ticks; offset++) {
                    captures.add(new Capture(sample, caseName, Angle.OBLIQUE, variant, offset,
                            true));
                }
            }
        }
    }

    static String manifest(String world, long worldSeed, long elementSeed, int plannedCaptures,
                           boolean bounded, List<CaseSummary> summary, List<Entry> entries) {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"matrix\": \"elesora-liquid-visual\",\n");
        json.append("  \"world\": \"").append(escape(world)).append("\",\n");
        json.append("  \"worldSeed\": ").append(worldSeed).append(",\n");
        json.append("  \"elementSeed\": ").append(elementSeed).append(",\n");
        json.append("  \"bounded\": ").append(bounded).append(",\n");
        json.append("  \"plannedCaptures\": ").append(plannedCaptures).append(",\n");
        json.append("  \"capturedEntries\": ").append(entries.size()).append(",\n");
        json.append("  \"summary\": [");
        for (int index = 0; index < summary.size(); index++) {
            json.append(index == 0 ? "\n" : ",\n");
            json.append(summaryJson(summary.get(index), "    "));
        }
        json.append(summary.isEmpty() ? "],\n" : "\n  ],\n");
        json.append("  \"entries\": [");
        for (int index = 0; index < entries.size(); index++) {
            json.append(index == 0 ? "\n" : ",\n");
            json.append(entryJson(entries.get(index), "    "));
        }
        json.append(entries.isEmpty() ? "]\n" : "\n  ]\n");
        json.append("}\n");
        return json.toString();
    }

    static String summaryJson(CaseSummary summary, String indent) {
        StringBuilder json = new StringBuilder();
        String field = indent + "  ";
        json.append(indent).append("{\"case\": \"").append(escape(summary.caseKey()))
                .append("\", \"ticks\": ").append(summary.ticks())
                .append(", \"passed\": ").append(summary.passed())
                .append(", \"failed\": ").append(summary.failed())
                .append(", \"skipped\": ").append(summary.skipped())
                .append(", \"maxDeltaVolume\": ").append(number(summary.maxDeltaVolume()))
                .append(", \"maxDeltaMoles\": ").append(number(summary.maxDeltaMoles()))
                .append(", \"anomalies\": ").append(summary.anomalies())
                .append(", \"series\": [");
        for (int index = 0; index < summary.series().size(); index++) {
            SeriesPoint point = summary.series().get(index);
            if (index > 0) {
                json.append(", ");
            }
            json.append("{\"t\": ").append(point.tickOffset())
                    .append(", \"volume\": ").append(number(point.volume()))
                    .append(", \"moles\": ").append(number(point.moles()))
                    .append(", \"layers\": ").append(point.layers()).append('}');
        }
        json.append("]}");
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
        json.append(field).append("\"variant\": \"").append(escape(entry.variant()))
                .append("\",\n");
        json.append(field).append("\"tickOffset\": ").append(entry.tickOffset()).append(",\n");
        json.append(field).append("\"player\": {\"x\": ").append(number(entry.x()))
                .append(", \"y\": ").append(number(entry.y()))
                .append(", \"z\": ").append(number(entry.z()))
                .append(", \"xRot\": ").append(number(entry.xRot()))
                .append(", \"yRot\": ").append(number(entry.yRot())).append("},\n");
        json.append(field).append("\"tick\": ").append(entry.tick()).append(",\n");
        json.append(field).append("\"clientTick\": ").append(entry.clientTick()).append(",\n");
        json.append(field).append("\"blockBefore\": \"").append(escape(entry.blockBefore()))
                .append("\",\n");
        json.append(field).append("\"blockAfter\": \"").append(escape(entry.blockAfter()))
                .append("\",\n");
        json.append(field).append("\"holderBefore\": \"").append(escape(entry.holderBefore()))
                .append("\",\n");
        json.append(field).append("\"holderAfter\": \"").append(escape(entry.holderAfter()))
                .append("\",\n");
        json.append(field).append("\"fluidAfter\": \"").append(escape(entry.fluidAfter()))
                .append("\",\n");
        json.append(field).append("\"fluidAmount\": ").append(entry.fluidAmount()).append(",\n");
        json.append(field).append("\"cellBefore\": ").append(cellStateJson(entry.cellBefore()))
                .append(",\n");
        json.append(field).append("\"cellAfter\": ").append(cellStateJson(entry.cellAfter()))
                .append(",\n");
        json.append(field).append("\"delta\": ").append(deltaJson(entry.delta())).append(",\n");
        json.append(field).append("\"anomaly\": \"").append(escape(entry.anomaly()))
                .append("\",\n");
        json.append(field).append("\"assertions\": [");
        List<Assertion> assertions = entry.assertions();
        for (int index = 0; index < assertions.size(); index++) {
            Assertion assertion = assertions.get(index);
            json.append(index == 0 ? "\n" : ",\n");
            json.append(field).append("  {\"name\": \"").append(escape(assertion.name()))
                    .append("\", \"expected\": \"").append(escape(assertion.expected()))
                    .append("\", \"actual\": \"").append(escape(assertion.actual()))
                    .append("\", \"pass\": ").append(assertion.pass())
                    .append(", \"skipped\": ").append(assertion.skipped()).append('}');
        }
        json.append(assertions.isEmpty() ? "],\n" : "\n" + field + "],\n");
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

    private static String deltaJson(Delta delta) {
        Delta value = delta == null ? Delta.ZERO : delta;
        return "{\"volume\": " + number(value.volume()) + ", \"moles\": "
                + number(value.moles()) + ", \"layers\": " + value.layers() + "}";
    }

    private static String cellStateJson(CellState state) {
        CellState value = state == null ? CellState.EMPTY : state;
        return "{\"formula\": \"" + escape(value.formula()) + "\", \"volume\": "
                + number(value.volume()) + ", \"temperature\": "
                + number(value.temperature()) + "}";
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
                    .append("\", \"volume\": ").append(number(layer.volume()))
                    .append(", \"moles\": ").append(number(layer.moles())).append('}');
        }
        json.append("]}");
        return json.toString();
    }

    static String number(double value) {
        double normalized = value == 0.0 ? 0.0 : value;
        if (normalized == Math.rint(normalized) && Math.abs(normalized) < 1.0e15) {
            return Long.toString((long) normalized);
        }
        String text = String.format(Locale.ROOT, "%.6f", normalized);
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
        List<String> files = new ArrayList<>(captures().size());
        for (Capture capture : captures()) {
            files.add(capture.file());
        }
        return List.copyOf(files);
    }
}
