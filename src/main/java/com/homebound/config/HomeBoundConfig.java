package com.homebound.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** Client config, saved as config/homebound-client.toml. */
public final class HomeBoundConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue BREADCRUMB_SPACING;
    public static final ForgeConfigSpec.IntValue BREADCRUMB_CAP;
    public static final ForgeConfigSpec.IntValue EXPLORE_RADIUS;
    public static final ForgeConfigSpec.BooleanValue TERRAIN_COLORS;
    public static final ForgeConfigSpec.BooleanValue MARKERS_ENABLED;
    public static final ForgeConfigSpec.IntValue MARKER_RANGE;
    public static final ForgeConfigSpec.BooleanValue GUIDANCE_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> GUIDANCE_DISABLED_WORLDS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("breadcrumbs");
        BREADCRUMB_SPACING = b
                .comment("Blocks walked (horizontally) between breadcrumb checkpoints.")
                .defineInRange("spacing", 10, 1, 256);
        BREADCRUMB_CAP = b
                .comment("Maximum checkpoints kept per dimension. The oldest are dropped first.")
                .defineInRange("maxPerDimension", 2000, 50, 100_000);
        b.pop();
        b.push("map");
        EXPLORE_RADIUS = b
                .comment("Chunks around the player (radius) that count as explored on the map.")
                .defineInRange("exploreRadius", 4, 1, 16);
        TERRAIN_COLORS = b
                .comment("Color explored chunks by their terrain (lightened so pins and the trail stay readable).")
                .define("terrainColors", true);
        b.pop();
        b.push("markers");
        MARKERS_ENABLED = b
                .comment("Show a light beam and a name label over pins near you in the world.")
                .define("enabled", true);
        MARKER_RANGE = b
                .comment("Pins closer than this (blocks, horizontal) get an in-world marker.")
                .defineInRange("range", 128, 16, 512);
        b.pop();
        b.push("guidance");
        GUIDANCE_ENABLED = b
                .comment("Routes, the direction HUD and the route line. false = off everywhere (the map and pins still work).")
                .define("enabled", true);
        GUIDANCE_DISABLED_WORLDS = b
                .comment("Worlds or servers where guidance is off, e.g. [\"New World\", \"play.example.com\"].",
                        "Use the singleplayer world's folder name or the server address as typed in the server list (case doesn't matter).")
                .defineListAllowEmpty("disabledWorlds", List::of, o -> o instanceof String);
        b.pop();
        SPEC = b.build();
    }

    private HomeBoundConfig() {
    }
}
