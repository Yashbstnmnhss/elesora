package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record DebugSceneRules(String floor, String wall, String air, String container,
                              boolean waterlogged, int interiorHeight, int wallHeight,
                              List<Offset> containers) {
    private static final String RESOURCE = "data/elesora/rules/debug_scene.json";
    private static final Codec<DebugSceneRules> STRICT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.STRING.fieldOf("floor").forGetter(DebugSceneRules::floor),
                    Codec.STRING.fieldOf("wall").forGetter(DebugSceneRules::wall),
                    Codec.STRING.fieldOf("air").forGetter(DebugSceneRules::air),
                    Codec.STRING.fieldOf("container").forGetter(DebugSceneRules::container),
                    Codec.BOOL.fieldOf("waterlogged").forGetter(DebugSceneRules::waterlogged),
                    Codec.INT.fieldOf("interior_height").forGetter(DebugSceneRules::interiorHeight),
                    Codec.INT.fieldOf("wall_height").forGetter(DebugSceneRules::wallHeight),
                    Offset.CODEC.listOf().fieldOf("containers").forGetter(DebugSceneRules::containers)
            ).apply(instance, DebugSceneRules::new));

    public static final DebugSceneRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<DebugSceneRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public static final class Holder {
        private static volatile DebugSceneRules rules = DEFAULT;

        private Holder() {
        }

        public static DebugSceneRules get() {
            return rules;
        }

        public static void set(DebugSceneRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }

    public record Offset(int x, int y, int z) {
        public static final Codec<Offset> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("x").forGetter(Offset::x),
                Codec.INT.fieldOf("y").forGetter(Offset::y),
                Codec.INT.fieldOf("z").forGetter(Offset::z)
        ).apply(instance, Offset::new));
    }
}
