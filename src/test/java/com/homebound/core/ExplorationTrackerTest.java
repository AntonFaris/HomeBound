package com.homebound.core;

import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.NavData;
import com.homebound.core.tracking.ExplorationTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExplorationTrackerTest {
    private static final String OW = "minecraft:overworld";

    private final NavData data = new NavData();

    @Test
    void chunkKeyRoundTripsNegativeCoordinates() {
        long key = ChunkKey.pack(-5, 1234);
        assertEquals(-5, ChunkKey.x(key));
        assertEquals(1234, ChunkKey.z(key));
        assertEquals(-1, ChunkKey.ofBlock(-0.5));
        assertEquals(-1, ChunkKey.ofBlock(-16));
        assertEquals(-2, ChunkKey.ofBlock(-17));
        assertEquals(0, ChunkKey.ofBlock(15.9));
    }

    @Test
    void marksACircleAroundThePlayer() {
        ExplorationTracker t = new ExplorationTracker(data, () -> 2);
        assertTrue(t.onPosition(OW, 8, 8));
        // radius 2 circle: dx^2 + dz^2 <= 4 -> 13 chunks
        assertEquals(13, data.exploredOrEmpty(OW).size());
        assertTrue(data.isExplored(OW, 2, 0));
        assertTrue(data.isExplored(OW, 1, 1));
        assertFalse(data.isExplored(OW, 2, 2), "corner is outside the circle");
    }

    @Test
    void onlyWorksWhenEnteringANewChunk() {
        ExplorationTracker t = new ExplorationTracker(data, () -> 1);
        assertTrue(t.onPosition(OW, 0, 0));
        assertFalse(t.onPosition(OW, 10, 10), "same chunk");
        assertTrue(t.onPosition(OW, 20, 0), "new chunk reveals a new column");
        assertFalse(t.onPosition(OW, 0, 0), "walking back reveals nothing new");
    }

    @Test
    void dimensionsAreSeparate() {
        ExplorationTracker t = new ExplorationTracker(data, () -> 1);
        t.onPosition(OW, 0, 0);
        assertTrue(t.onPosition("minecraft:the_nether", 0, 0));
        assertEquals(5, data.exploredOrEmpty("minecraft:the_nether").size());
        assertTrue(data.exploredOrEmpty("minecraft:the_end").isEmpty());
    }
}
