package com.homebound.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client config, saved as config/homebound-client.toml. */
public final class HomeBoundConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue BREADCRUMB_SPACING;
    public static final ForgeConfigSpec.IntValue BREADCRUMB_CAP;
    public static final ForgeConfigSpec.IntValue EXPLORE_RADIUS;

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
        b.pop();
        SPEC = b.build();
    }

    private HomeBoundConfig() {
    }
}
