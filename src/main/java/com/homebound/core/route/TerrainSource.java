package com.homebound.core.route;

// gives the route planner the ground around a point. Implemented by the platform layer.
@FunctionalInterface
public interface TerrainSource {
    // the terrain around center in dimension, or null if it isn't available
    TerrainGrid around(String dimension, Point center);
}
