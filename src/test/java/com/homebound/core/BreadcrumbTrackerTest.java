package com.homebound.core;

import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.NavData;
import com.homebound.core.tracking.BreadcrumbTracker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BreadcrumbTrackerTest {
    private static final String OW = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";
    private static final int SPACING = 10;

    private final NavData data = new NavData();

    private BreadcrumbTracker tracker(int cap) {
        return new BreadcrumbTracker(data, () -> SPACING, () -> cap);
    }

    /** Walks in the overworld from x = 0 along +X, one step per tick, like a real player would. */
    private static void walk(BreadcrumbTracker t, double toX, double step) {
        int steps = (int) Math.round(toX / step);
        for (int i = 0; i <= steps; i++) {
            t.onPosition(OW, i * step, 64, 0);
        }
    }

    @Test
    void logsACheckpointEveryTenBlocks() {
        BreadcrumbTracker t = tracker(2000);
        walk(t, 100, 0.2);
        List<Breadcrumb> trail = new ArrayList<>(data.breadcrumbs(OW));
        assertEquals(11, trail.size()); // 0, 10, 20 ... 100
        assertTrue(trail.get(0).segmentStart());
        for (int i = 1; i < trail.size(); i++) {
            assertFalse(trail.get(i).segmentStart());
            assertEquals(SPACING, trail.get(i).x() - trail.get(i - 1).x());
        }
    }

    @Test
    void standingStillLogsNothingExtra() {
        BreadcrumbTracker t = tracker(2000);
        assertTrue(t.onPosition(OW, 0, 64, 0));
        for (int i = 0; i < 100; i++) {
            assertFalse(t.onPosition(OW, 3, 64 + i, 3)); // moving vertically doesn't count
        }
        assertEquals(1, data.breadcrumbs(OW).size());
    }

    @Test
    void capDropsOldestAndKeepsHeadAsSegmentStart() {
        BreadcrumbTracker t = tracker(5);
        walk(t, 200, 1);
        List<Breadcrumb> trail = new ArrayList<>(data.breadcrumbs(OW));
        assertEquals(5, trail.size());
        assertEquals(200, trail.get(4).x());
        assertEquals(160, trail.get(0).x());
        assertTrue(trail.get(0).segmentStart());
    }

    @Test
    void dimensionChangeAndTeleportStartNewSegments() {
        BreadcrumbTracker t = tracker(2000);
        walk(t, 20, 1);
        t.onPosition(NETHER, 0, 64, 0);
        assertTrue(data.breadcrumbs(NETHER).getLast().segmentStart());

        t.onPosition(OW, 20, 64, 0); // back in the overworld
        assertTrue(data.breadcrumbs(OW).getLast().segmentStart());

        t.onPosition(OW, 1000, 64, 0); // /tp
        assertTrue(data.breadcrumbs(OW).getLast().segmentStart());
        assertEquals(1000, data.breadcrumbs(OW).getLast().x());
    }

    @Test
    void breakSegmentMarksNextPoint() {
        BreadcrumbTracker t = tracker(2000);
        walk(t, 30, 1);
        int before = data.breadcrumbs(OW).size();
        t.breakSegment();
        assertTrue(t.onPosition(OW, 30.5, 64, 0)); // logged immediately even though < 10 blocks
        assertEquals(before + 1, data.breadcrumbs(OW).size());
        assertTrue(data.breadcrumbs(OW).getLast().segmentStart());
    }
}
