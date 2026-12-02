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
 * @param viaPortal  true if this route ends at a portal the player used, because the pin is in another
 *                   dimension (fix #11); after the player goes through, the next leg is planned
 */
public record Route(String pinId, String dimension, List<Point> points, double length, boolean usesTrail,
                    boolean viaPortal) {
    public Route {
        points = List.copyOf(points);
        if (points.size() < 2) {
            throw new IllegalArgumentException("A route needs at least 2 points");
        }
    }

    /** A route that ends at the pin itself. */
    public Route(String pinId, String dimension, List<Point> points, double length, boolean usesTrail) {
        this(pinId, dimension, points, length, usesTrail, false);
    }

    /** The same route, marked as leading to a portal. */
    public Route toPortal() {
        return new Route(pinId, dimension, points, length, usesTrail, true);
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
