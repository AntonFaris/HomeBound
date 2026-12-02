package com.homebound.core.route;

import java.util.List;

/**
 * A planned route to a pin (FR-04).
 *
 * @param pinId      the destination pin
 * @param dimension  the dimension the route is in
 * @param points     waypoints from the start position to the pin (at least 2)
 * @param length     total horizontal walking distance in blocks
 * @param usesTrail  true if part of the route follows the player's breadcrumbs;
 *                   false means the straight-line fallback (no useful trail)
 */
public record Route(String pinId, String dimension, List<Point> points, double length, boolean usesTrail) {
    public Route {
        points = List.copyOf(points);
        if (points.size() < 2) {
            throw new IllegalArgumentException("A route needs at least 2 points");
        }
    }

    public Point start() {
        return points.get(0);
    }

    public Point end() {
        return points.get(points.size() - 1);
    }

    public static double lengthOf(List<Point> points) {
        double total = 0;
        for (int i = 1; i < points.size(); i++) {
            total += points.get(i - 1).distanceTo(points.get(i));
        }
        return total;
    }
}
