package com.homebound.core.map;

import com.homebound.core.ui.Contrast;
import com.homebound.core.ui.Palette;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapShadingTest {
    @Test
    void everyTerrainColorKeepsPinsAndTheTrailReadable() {
        Random random = new Random(3);
        int[] samples = new int[1000];
        samples[0] = 0x000000;
        samples[1] = 0x4040FF; // water
        samples[2] = 0x007C00; // plants
        samples[3] = 0xFFFFFF; // snow
        for (int i = 4; i < samples.length; i++) {
            samples[i] = random.nextInt(0x1000000);
        }
        for (int rgb : samples) {
            int shown = MapShading.forMap(rgb);
            assertTrue(Contrast.ratio(shown, Palette.OUTLINE) >= Contrast.MINIMUM, Integer.toHexString(rgb));
            assertTrue(Contrast.ratio(shown, Palette.TRAIL) >= Contrast.MINIMUM, Integer.toHexString(rgb));
            assertEquals(0xFF, shown >>> 24, "opaque");
        }
    }

    @Test
    void lightColorsAreKeptAsTheyAre() {
        assertEquals(0xFFFFFFFF, MapShading.forMap(0xFFFFFF));
        assertEquals(Palette.EXPLORED, MapShading.forMap(Palette.EXPLORED & 0xFFFFFF));
    }

    @Test
    void averageMixesTheSampledColors() {
        assertEquals(0x7F7F7F, MapShading.average(new int[]{0x000000, 0xFFFFFF, 0x123456}, 2), "only the first 2 are used");
        assertEquals(Palette.EXPLORED & 0xFFFFFF, MapShading.average(new int[0], 0));
    }
}
