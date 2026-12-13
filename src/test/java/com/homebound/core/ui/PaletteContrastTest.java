package com.homebound.core.ui;

import org.junit.jupiter.api.Test;

import static com.homebound.core.ui.Palette.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * text and markers need at least 4.5:1 contrast against what they are drawn on.
 * Translucent backgrounds are checked over every surface they can sit on.
 */
class PaletteContrastTest {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    // the world behind the HUD can be anything; these are the two extremes
    private static final int[] ANY_WORLD = {WHITE, BLACK};
    // unexplored parchment plus the darkest and brightest a map pixel can be
    private static final int[] MAP_GROUND = {PARCHMENT, MAP_DARKEST, MAP_BRIGHTEST};

    @Test
    void contrastMathMatchesWcag() {
        assertEquals(21.0, Contrast.ratio(BLACK, WHITE), 1e-9);
        assertEquals(1.0, Contrast.ratio(PARCHMENT, PARCHMENT), 1e-9);
        assertEquals(0xFF808080, Contrast.over(0x80FFFFFF, BLACK) & 0xFFFEFEFE);
    }

    @Test
    void textIsReadableEverywhereItIsDrawn() {
        textOn(PANEL, new int[]{WHITE}, PANEL_TEXT, PANEL_TEXT_DIM, STATUS);         // pin list, dialog, route card
        textOn(ROW_SELECTED, new int[]{PANEL}, PANEL_TEXT, PANEL_TEXT_DIM);          // selected row
        textOn(ROW_HOVER, new int[]{PANEL}, PANEL_TEXT, PANEL_TEXT_DIM);             // hovered row
        textOn(LABEL_BG, MAP_GROUND, TEXT);                                          // pin names on the map
        textOn(LABEL_BG, ANY_WORLD, TEXT);                                           // pin labels in the world
        textOn(NAV_GREEN, new int[]{WHITE}, TEXT);                                   // directions banner
        textOn(NAV_GREEN_DARK, new int[]{WHITE}, TEXT, NAV_TEXT_DIM);                // banner strip
        textOn(TOAST_BG, new int[]{WHITE}, TOAST_TITLE, TEXT);                       // toasts
    }

    @Test
    void markersStandOutFromTheirBackground() {
        // each marker has a black edge and a bright body; one of them must work on every background
        marker("trail dot", MAP_GROUND, OUTLINE, TRAIL);
        marker("route on the map", MAP_GROUND, ROUTE_CASING, ROUTE);
        marker("portal", MAP_GROUND, OUTLINE, PORTAL);
        marker("route line in the world", ANY_WORLD, ROUTE_CASING, ROUTE);
    }

    private static void textOn(int background, int[] under, int... textColors) {
        for (int surface : surfaces(background, under)) {
            for (int text : textColors) {
                double ratio = Contrast.ratio(text, surface);
                assertTrue(ratio >= Contrast.MINIMUM, String.format("text %08X on %08X (over %08X): %.2f",
                        text, background, surface, ratio));
            }
        }
    }

    private static void marker(String name, int[] backgrounds, int... parts) {
        for (int bg : backgrounds) {
            double best = 0;
            for (int part : parts) {
                best = Math.max(best, Contrast.ratio(part, bg));
            }
            assertTrue(best >= Contrast.MINIMUM, String.format("%s on %08X: %.2f", name, bg, best));
        }
    }

    private static int[] surfaces(int background, int[] under) {
        int[] result = new int[under.length];
        for (int i = 0; i < under.length; i++) {
            result[i] = Contrast.over(background, under[i]);
        }
        return result;
    }
}
