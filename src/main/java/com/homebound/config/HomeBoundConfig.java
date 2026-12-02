package com.homebound.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client config, saved as config/homebound-client.toml. */
public final class HomeBoundConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue BREADCRUMB_SPACING;
    public static final ForgeConfigSpec.IntValue BREADCRUMB_CAP;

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
        SPEC = b.build();
    }

    private HomeBoundConfig() {
    }
}
