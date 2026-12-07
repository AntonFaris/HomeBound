package com.homebound.core.model;

import java.util.List;

/**
 * The 8 pin swatches (FR-03). Each one is a Minecraft dye color, so a pin can be drawn with the matching
 * vanilla banner marker on the map and a banner item in the lists.
 */
public final class PinColors {
    public static final int RED = 0xFFB02E26;
    public static final int ORANGE = 0xFFF9801D;
    public static final int YELLOW = 0xFFFED83D;
    public static final int LIME = 0xFF80C71F;
    public static final int LIGHT_BLUE = 0xFF3AB3DA;
    public static final int BLUE = 0xFF3C44AA;
    public static final int PURPLE = 0xFF8932B8;
    public static final int MAGENTA = 0xFFC74EBD;

    public static final List<Integer> SWATCHES = List.of(RED, ORANGE, YELLOW, LIME, LIGHT_BLUE, BLUE, PURPLE, MAGENTA);

    public static final int WORLD_ORIGIN = LIGHT_BLUE;
    public static final int HOME_RESPAWN = ORANGE;

    // all 16 dye colors in dye id order (white = 0 ... black = 15), as Minecraft defines them
    private static final int[] DYES = {
            0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21
    };

    private PinColors() {
    }

    /** Dye id (0 = white ... 15 = black) closest to a color. Saves from before the dye swatches use other colors. */
    public static int dyeId(int argb) {
        int best = 0;
        long bestDist = Long.MAX_VALUE;
        for (int i = 0; i < DYES.length; i++) {
            long dr = (DYES[i] >> 16 & 0xFF) - (argb >> 16 & 0xFF);
            long dg = (DYES[i] >> 8 & 0xFF) - (argb >> 8 & 0xFF);
            long db = (DYES[i] & 0xFF) - (argb & 0xFF);
            long d = 3 * dr * dr + 4 * dg * dg + 2 * db * db;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }
}
