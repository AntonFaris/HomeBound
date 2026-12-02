package com.homebound.core.route;

/** A position along a route, in block coordinates (y is kept for the in-world route line). */
public record Point(double x, double y, double z) {
    /** Horizontal (x/z) distance; routes and the HUD measure distance on the ground plane. */
    public double distanceTo(Point other) {
        return distance(x, z, other.x, other.z);
    }

    public static double distance(double x1, double z1, double x2, double z2) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
