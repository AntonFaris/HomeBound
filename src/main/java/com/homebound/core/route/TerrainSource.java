package com.homebound.core.route;

/** Gives the route planner the ground around a point (fix #10). Implemented by the platform layer. */
@FunctionalInterface
public interface TerrainSource {
    /** The terrain around {@code center} in {@code dimension}, or null if it isn't available. */
    TerrainGrid around(String dimension, Point center);
}
