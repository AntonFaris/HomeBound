package com.homebound.core.route;

/**
 * What the HUD shows right now (FR-05).
 *
 * @param remaining     horizontal blocks left along the route
 * @param target        the point the HUD arrow points at (a little way ahead along the route)
 * @param turn          the next real turn, or null if the route goes straight to the end
 * @param turnDistance  blocks along the route until that turn (0 if {@code turn} is null)
 * @param offRoute      horizontal blocks between the player and the nearest point of the route ahead
 */
public record Guidance(double remaining, Point target, Turn turn, double turnDistance, double offRoute) {
    public enum Turn { LEFT, RIGHT }
}
