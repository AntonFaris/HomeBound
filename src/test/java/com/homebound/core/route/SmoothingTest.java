package com.homebound.core.route;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmoothingTest {
    private static final List<Point> CORNER = List.of(new Point(0, 64, 0), new Point(10, 64, 0), new Point(10, 64, 10));

    @Test
    void endsStayWhereTheyWere() {
        List<Point> out = Smoothing.chaikin(CORNER, 3);
        assertEquals(CORNER.get(0), out.get(0));
        assertEquals(CORNER.get(2), out.get(out.size() - 1));
    }

    @Test
    void cornerGetsCutButTheLineStaysClose() {
        List<Point> out = Smoothing.chaikin(CORNER, 3);
        assertTrue(out.size() > CORNER.size());
        for (Point p : out) {
            assertTrue(p.x() <= 10 && p.z() >= 0, "never swings outside the corner: " + p);
            double toOriginal = Math.min(Math.abs(p.z()), Math.abs(10 - p.x()));
            assertTrue(toOriginal <= 2.5, "stays near the original line: " + p);
        }
        assertTrue(out.stream().noneMatch(p -> p.x() == 10 && p.z() == 0), "the sharp corner itself is gone");
    }

    @Test
    void straightLinesAndShortRoutesAreLeftAlone() {
        List<Point> two = List.of(new Point(0, 0, 0), new Point(5, 0, 5));
        assertEquals(two, Smoothing.chaikin(two, 3));
        List<Point> straight = Smoothing.chaikin(List.of(new Point(0, 0, 0), new Point(5, 0, 0), new Point(10, 0, 0)), 2);
        assertTrue(straight.stream().allMatch(p -> p.z() == 0));
    }
}
