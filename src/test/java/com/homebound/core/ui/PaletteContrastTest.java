package com.homebound.core.ui;

import org.junit.jupiter.api.Test;

import static com.homebound.core.ui.Palette.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NFR-07: text and markers need at least 4.5:1 contrast against what they are drawn on.
 * Translucent backgrounds are checked over every surface they can sit on.
 */
class PaletteContrastTest {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    /** The game world behind the HUD can be anything; these are the two extremes. */
    private static final int[] ANY_WORLD = {WHITE, BLACK};
    private static final int[] MAP_GROUND = {EXPLORED, UNEXPLORED};

    @Test
    void contrastMathMatchesWcag() {
        assertEquals(21.0, Contrast.ratio(BLACK, WHITE), 1e-9);
        assertEquals(1.0, Contrast.ratio(EXPLORED, EXPLORED), 1e-9);
        assertEquals(0xFF808080, Contrast.over(0x80FFFFFF, BLACK) & 0xFFFEFEFE);
    }

    @Test
    void textIsReadableEverywhereItIsDrawn() {
        textOn(PANEL_BG, MAP_GROUND, TEXT, TEXT_DIM);          // pin list
        textOn(CARD_BG, MAP_GROUND, TEXT);                     // route card
        textOn(FOOTER_BG, MAP_GROUND, TEXT_DIM, STATUS);       // footer hint, status, coordinates
        textOn(LABEL_BG, MAP_GROUND, TEXT);                    // selected pin name
        textOn(LABEL_BG, ANY_WORLD, TEXT);                     // in-world pin marker labels
        textOn(DIALOG_BG, ANY_WORLD, TEXT, TEXT_DIM);          // pin dialog and toasts
        textOn(HUD_BG, ANY_WORLD, TEXT, HUD_TEXT_DIM);         // route HUD
    }

    @Test
    void markersStandOutFromTheirBackground() {
        // Each marker has a dark edge and a bright body; one of them must contrast with each background.
        marker("trail dot", new int[]{EXPLORED}, TRAIL);                    // the trail is always on explored ground
        marker("pin", new int[]{EXPLORED}, OUTLINE);                        // pins can only be on explored ground
        marker("portal", MAP_GROUND, OUTLINE, PORTAL);                      // portals the player used
        marker("player arrow", MAP_GROUND, OUTLINE, TEXT);
        marker("route on the map", MAP_GROUND, OUTLINE, ROUTE);
        marker("HUD arrow", surfaces(HUD_BG, ANY_WORLD), OUTLINE, ROUTE);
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

    private static void marker(String name, int[] backgrounds, int... edges) {
        for (int bg : backgrounds) {
            double best = 0;
            for (int edge : edges) {
                best = Math.max(best, Contrast.ratio(edge, bg));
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
