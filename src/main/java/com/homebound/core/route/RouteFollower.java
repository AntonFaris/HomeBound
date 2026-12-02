package com.homebound.core.route;

import java.util.List;

/**
 * Tracks the player's progress along an active {@link Route} and works out the HUD guidance (FR-05).
 * Progress only moves forward, so walking back over an earlier part of the route doesn't confuse it.
 */
public final class RouteFollower {
    /** The HUD arrow points at the spot this far ahead along the route. */
    public static final double LOOK_AHEAD = 8.0;
    /** A change of direction smaller than this (degrees) is not announced as a turn. */
    public static final double TURN_THRESHOLD_DEGREES = 35.0;
    /** How many segments ahead to search for the player's position each update. */
    private static final int SEARCH_WINDOW = 12;

    private final Route route;
    private int segment;
    private Guidance latest;

    public RouteFollower(Route route) {
        this.route = route;
    }

    public Route route() {
        return route;
    }

    /** The guidance from the last {@link #update}, or null before the first one. */
    public Guidance latest() {
        return latest;
    }

    public Guidance update(double playerX, double playerZ) {
        List<Point> pts = route.points();
        int lastSegment = pts.size() - 2;

        // Find the closest point on the route, searching forward from the current segment.
        double bestDist = Double.POSITIVE_INFINITY;
        int bestSegment = segment;
        double bestT = 0;
        for (int s = segment; s <= Math.min(lastSegment, segment + SEARCH_WINDOW); s++) {
            Point a = pts.get(s);
            Point b = pts.get(s + 1);
            double t = projection(playerX, playerZ, a, b);
            double d = Point.distance(playerX, playerZ, a.x() + t * (b.x() - a.x()), a.z() + t * (b.z() - a.z()));
            if (d < bestDist - 1e-9) {
                bestDist = d;
                bestSegment = s;
                bestT = t;
            }
        }
        segment = bestSegment;

        Point a = pts.get(segment);
        Point b = pts.get(segment + 1);
        double onX = a.x() + bestT * (b.x() - a.x());
        double onZ = a.z() + bestT * (b.z() - a.z());
        double toSegmentEnd = Point.distance(onX, onZ, b.x(), b.z());

        // Remaining = from the player to the route, then along the rest of the route.
        double remaining = bestDist + toSegmentEnd;
        for (int s = segment + 1; s <= lastSegment; s++) {
            remaining += pts.get(s).distanceTo(pts.get(s + 1));
        }

        Point target = pointAhead(onX, onZ, LOOK_AHEAD);

        // Next turn: the first waypoint ahead where the direction changes enough.
        Guidance.Turn turn = null;
        double turnDistance = 0;
        double along = toSegmentEnd;
        for (int k = segment + 1; k <= lastSegment; k++) {
            double angle = turnAngle(pts.get(k - 1), pts.get(k), pts.get(k + 1));
            if (Math.abs(angle) >= TURN_THRESHOLD_DEGREES) {
                turn = angle > 0 ? Guidance.Turn.RIGHT : Guidance.Turn.LEFT;
                turnDistance = along;
                break;
            }
            along += pts.get(k).distanceTo(pts.get(k + 1));
        }

        latest = new Guidance(remaining, target, turn, turnDistance, bestDist);
        return latest;
    }

    /** The point {@code distance} blocks ahead of (onX, onZ) along the route, or the end. */
    private Point pointAhead(double onX, double onZ, double distance) {
        List<Point> pts = route.points();
        double left = distance;
        double fromX = onX;
        double fromZ = onZ;
        for (int s = segment; s < pts.size() - 1; s++) {
            Point next = pts.get(s + 1);
            double len = Point.distance(fromX, fromZ, next.x(), next.z());
            if (len >= left && len > 0) {
                double f = left / len;
                return new Point(fromX + f * (next.x() - fromX), next.y(), fromZ + f * (next.z() - fromZ));
            }
            left -= len;
            fromX = next.x();
            fromZ = next.z();
        }
        return route.end();
    }

    /** Where along a-b (0..1) the player's position projects. */
    private static double projection(double px, double pz, Point a, Point b) {
        double abx = b.x() - a.x();
        double abz = b.z() - a.z();
        double lenSq = abx * abx + abz * abz;
        if (lenSq == 0) {
            return 0;
        }
        return Math.max(0, Math.min(1, ((px - a.x()) * abx + (pz - a.z()) * abz) / lenSq));
    }

    /**
     * Signed change of direction at {@code at}, in degrees. Positive = right turn, negative = left
     * (Minecraft's x is east and z is south, so heading east then south is a right turn).
     */
    static double turnAngle(Point before, Point at, Point after) {
        double ax = at.x() - before.x();
        double az = at.z() - before.z();
        double bx = after.x() - at.x();
        double bz = after.z() - at.z();
        if ((ax == 0 && az == 0) || (bx == 0 && bz == 0)) {
            return 0;
        }
        double cross = ax * bz - az * bx;
        double dot = ax * bx + az * bz;
        return Math.toDegrees(Math.atan2(cross, dot));
    }

    /**
     * How far the HUD arrow should turn from "straight ahead" to point at the target, in degrees.
     * Positive = clockwise on screen (target to the player's right). Minecraft yaw 0 faces south (+z).
     */
    public static double relativeBearing(float yawDegrees, double fromX, double fromZ, double toX, double toZ) {
        double yaw = Math.toRadians(yawDegrees);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double tx = toX - fromX;
        double tz = toZ - fromZ;
        if (tx == 0 && tz == 0) {
            return 0;
        }
        return Math.toDegrees(Math.atan2(fx * tz - fz * tx, fx * tx + fz * tz));
    }
}
