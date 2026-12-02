package com.homebound.core.model;

import java.util.List;

/** The 8 high-contrast pin swatches (FR-03), as opaque ARGB ints. */
public final class PinColors {
    public static final int RED = 0xFFE6194B;
    public static final int GREEN = 0xFF3CB44B;
    public static final int YELLOW = 0xFFFFE119;
    public static final int BLUE = 0xFF4363D8;
    public static final int ORANGE = 0xFFF58231;
    public static final int PURPLE = 0xFF911EB4;
    public static final int CYAN = 0xFF42D4F4;
    public static final int MAGENTA = 0xFFF032E6;

    /** The color picker choices. Used by the Phase 2 pin modal (WF-03). */
    @SuppressWarnings("unused")
    public static final List<Integer> SWATCHES =
            List.of(RED, GREEN, YELLOW, BLUE, ORANGE, PURPLE, CYAN, MAGENTA);

    public static final int WORLD_ORIGIN = CYAN;
    public static final int HOME_RESPAWN = ORANGE;

    private PinColors() {
    }
}
