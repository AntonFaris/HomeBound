package com.homebound.core.tracking;

import com.homebound.core.model.Breadcrumb;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrailCompactorTest {
    @Test
    void oldStraightStretchesShrinkToTheirEndsAndCornersStay() {
        Deque<Breadcrumb> trail = new ArrayDeque<>();
        for (int i = 0; i <= 50; i++) {
            trail.add(new Breadcrumb(i * 10, 64, 0, i == 0)); // east
        }
        for (int i = 1; i <= 50; i++) {
            trail.add(new Breadcrumb(500, 64, i * 10, false)); // south
        }
        int newest = trail.size() - trail.size() / 2;
        TrailCompactor.compactOldestHalf(trail);
        List<Breadcrumb> list = new ArrayList<>(trail);
        assertEquals(new Breadcrumb(0, 64, 0, true), list.get(0));
        assertTrue(list.contains(new Breadcrumb(500, 64, 0, false)), "corner kept");
        assertEquals(new Breadcrumb(500, 64, 500, false), list.get(list.size() - 1));
        assertTrue(list.size() <= newest + 3, "old half shrank to a few points, was " + list.size());
    }

    @Test
    void segmentStartsAndHeightChangesAreKept() {
        Deque<Breadcrumb> trail = new ArrayDeque<>();
        for (int i = 0; i < 20; i++) {
            int y = i == 5 ? 80 : 64; // a hill top in the middle of a straight line
            trail.add(new Breadcrumb(i * 10, y, 0, i == 0 || i == 10)); // a new segment at i = 10
        }
        for (int i = 20; i < 40; i++) {
            trail.add(new Breadcrumb(i * 10, 64, 0, false));
        }
        TrailCompactor.compactOldestHalf(trail);
        List<Breadcrumb> list = new ArrayList<>(trail);
        assertTrue(list.contains(new Breadcrumb(50, 80, 0, false)), "height change kept");
        assertTrue(list.contains(new Breadcrumb(100, 64, 0, true)), "segment start kept");
        assertTrue(list.contains(new Breadcrumb(90, 64, 0, false)), "end of the first segment kept");
        assertTrue(list.contains(new Breadcrumb(190, 64, 0, false)), "last old point kept");
    }
}
