package com.homebound.core.ui;

/** WCAG 2 contrast math for ARGB colors (NFR-07: text and markers need at least 4.5:1). */
public final class Contrast {
    public static final double MINIMUM = 4.5;

    private Contrast() {
    }

    /** Contrast ratio between two opaque colors (alpha ignored), from 1 (same) to 21 (black on white). */
    public static double ratio(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** The color seen when {@code top} (with its alpha) is drawn over the opaque {@code bottom}. */
    public static int over(int top, int bottom) {
        double alpha = (top >>> 24) / 255.0;
        int r = mix(top >> 16, bottom >> 16, alpha);
        int g = mix(top >> 8, bottom >> 8, alpha);
        int b = mix(top, bottom, alpha);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** WCAG relative luminance, 0 (black) to 1 (white). */
    public static double luminance(int argb) {
        return 0.2126 * channel(argb >> 16) + 0.7152 * channel(argb >> 8) + 0.0722 * channel(argb);
    }

    private static double channel(int value) {
        double c = (value & 0xFF) / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static int mix(int top, int bottom, double alpha) {
        return (int) Math.round((top & 0xFF) * alpha + (bottom & 0xFF) * (1 - alpha));
    }
}
