package com.homebound.core.map;

import com.homebound.core.ui.Contrast;
import com.homebound.core.ui.Palette;

/**
 * Terrain colors for the map (one color per explored chunk). Real block colors can be very dark (forests,
 * deep water), which would hide the black pin outlines and the dark trail, so every color is lightened
 * towards white just enough to keep {@link Contrast#MINIMUM} against both (NFR-07). The result is a soft,
 * paper-map look.
 */
public final class MapShading {
    private static final double STEP = 0.05;

    private MapShading() {
    }

    /** The color to draw for a chunk whose sampled terrain color is {@code rgb} (alpha ignored). */
    public static int forMap(int rgb) {
        int color = 0xFF000000 | rgb;
        for (double towardsWhite = 0; towardsWhite <= 1.0; towardsWhite += STEP) {
            int c = Contrast.over(alpha(towardsWhite) | 0xFFFFFF, color);
            if (Contrast.ratio(c, Palette.TRAIL) >= Contrast.MINIMUM && Contrast.ratio(c, Palette.OUTLINE) >= Contrast.MINIMUM) {
                return c;
            }
        }
        return 0xFFFFFFFF;
    }

    /** Average of several RGB colors (alpha ignored); {@code count} entries of {@code colors} are used. */
    public static int average(int[] colors, int count) {
        if (count <= 0) {
            return Palette.EXPLORED & 0xFFFFFF;
        }
        long r = 0;
        long g = 0;
        long b = 0;
        for (int i = 0; i < count; i++) {
            r += colors[i] >> 16 & 0xFF;
            g += colors[i] >> 8 & 0xFF;
            b += colors[i] & 0xFF;
        }
        return (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
    }

    private static int alpha(double fraction) {
        return (int) Math.round(Math.min(1.0, fraction) * 255) << 24;
    }
}
