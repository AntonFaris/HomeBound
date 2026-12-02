package com.homebound.core;

import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.route.Point;
import com.homebound.core.storage.NavDataStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** NFR-08: at least 100 pins and a large explored map stay fast and fully saved. */
class ScaleTest {
    private static final String OW = "minecraft:overworld";
    private static final int PINS = 200;

    @TempDir
    Path dir;

    /** 200 pins, a full 2000-checkpoint trail and ~40,000 explored chunks (a 3,200 × 3,200 block area). */
    private static NavSession bigWorld() {
        NavSession session = new NavSession(new NavData(), () -> 10, () -> 2000, () -> 4, () -> { });
        Random random = new Random(7);
        for (int i = 0; i < PINS; i++) {
            session.addCustomPin("", OW, random.nextInt(4000) - 2000, 64, random.nextInt(4000) - 2000,
                    PinColors.SWATCHES.get(i % PinColors.SWATCHES.size()));
        }
        // A full trail: 2000 winding checkpoints 10 blocks apart (added directly, so none are simplified away).
        double x = 0;
        double z = 0;
        double heading = 0;
        for (int i = 0; i < 2000; i++) {
            heading += (random.nextDouble() - 0.5) * 1.2;
            x += 10 * Math.cos(heading);
            z += 10 * Math.sin(heading);
            session.data().breadcrumbs(OW).add(new Breadcrumb((int) x, 64, (int) z, i == 0));
        }
        for (int cx = -100; cx < 100; cx++) {
            for (int cz = -100; cz < 100; cz++) {
                session.data().explored(OW).add(ChunkKey.pack(cx, cz));
            }
        }
        return session;
    }

    @Test
    void routingToEachOfTheFirst100PinsTakesUnderOneSecondEach() {
        NavSession session = bigWorld();
        assertEquals(2000, session.data().breadcrumbs(OW).size());
        List<Pin> pins = session.pinsIn(OW);
        Point start = new Point(0.5, 64, 0.5);
        long slowest = 0;
        for (Pin pin : pins.subList(0, 100)) {
            long t0 = System.nanoTime();
            assertTrue(session.planRoute(pin.id(), OW, start).isPresent());
            slowest = Math.max(slowest, System.nanoTime() - t0);
        }
        assertTrue(slowest < 1_000_000_000L, "slowest route took " + slowest / 1_000_000 + " ms");
    }

    @Test
    void everyPinAndChunkSurvivesASaveAndReload() {
        NavSession session = bigWorld();
        Path file = dir.resolve("nav_data.json");
        long t0 = System.nanoTime();
        try (NavDataStore store = new NavDataStore(file)) {
            store.saveSync(session.data());
        }
        NavData loaded;
        try (NavDataStore store = new NavDataStore(file)) {
            loaded = store.load();
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;

        assertEquals(PINS, loaded.pins().size());
        assertEquals(40_000, loaded.explored(OW).size());
        assertEquals(2000, loaded.breadcrumbs(OW).size());
        assertTrue(ms < 5000, "save + load took " + ms + " ms");
    }

    @Test
    void searchingManyPinsIsInstant() {
        NavSession session = bigWorld();
        long t0 = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            session.searchPins(OW, "pin 1");
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        // "Saved Pin 1", "Saved Pin 10".."19", "Saved Pin 100".."199" = 111 matches.
        assertEquals(111, session.searchPins(OW, "pin 1").size());
        assertTrue(ms < 1000, "1000 searches took " + ms + " ms");
    }
}
