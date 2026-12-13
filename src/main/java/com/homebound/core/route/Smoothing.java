package com.homebound.core.route;

import java.util.ArrayList;
import java.util.List;

// rounds the corners of a route so the drawn line curves like a road instead of zigzagging
public final class Smoothing {
    private Smoothing() {
    }

    /**
     * Chaikin corner cutting: every pass swaps each corner for two points a quarter of the way along its
     * segments. The ends stay put, and the line never moves more than half a segment from the original.
     */
    public static List<Point> chaikin(List<Point> points, int passes) {
        List<Point> current = points;
        for (int pass = 0; pass < passes && current.size() > 2; pass++) {
            List<Point> next = new ArrayList<>(current.size() * 2);
            next.add(current.get(0));
            for (int i = 0; i < current.size() - 1; i++) {
                Point a = current.get(i);
                Point b = current.get(i + 1);
                if (i > 0) {
                    next.add(lerp(a, b, 0.25));
                }
                if (i < current.size() - 2) {
                    next.add(lerp(a, b, 0.75));
                }
            }
            next.add(current.get(current.size() - 1));
            current = next;
        }
        return current;
    }

    private static Point lerp(Point a, Point b, double t) {
        return new Point(a.x() + t * (b.x() - a.x()), a.y() + t * (b.y() - a.y()), a.z() + t * (b.z() - a.z()));
    }
}
