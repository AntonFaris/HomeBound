package com.homebound.core.route;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RouteFollowerTest {
    private static final double EPS = 1e-6;

    /** East 100 blocks, then a right turn south for 50. */
    private static RouteFollower eastThenSouth() {
        List<Point> pts = List.of(new Point(0, 64, 0), new Point(100, 64, 0), new Point(100, 64, 50));
        return new RouteFollower(new Route("p", "minecraft:overworld", pts, Route.lengthOf(pts), true));
    }

    @Test
    void remainingDistanceAndUpcomingRightTurn() {
        RouteFollower f = eastThenSouth();
        Guidance g = f.update(20, 0);
        assertEquals(130, g.remaining(), EPS);
        assertEquals(Guidance.Turn.RIGHT, g.turn());
        assertEquals(80, g.turnDistance(), EPS);
        assertEquals(28, g.target().x(), EPS); // 8 blocks ahead
        assertEquals(0, g.target().z(), EPS);
    }

    @Test
    void offRouteDistanceIsIncluded() {
        Guidance g = eastThenSouth().update(20, 5); // 5 blocks to the side of the route
        assertEquals(5 + 130, g.remaining(), EPS);
    }

    @Test
    void afterTheCornerThereIsNoMoreTurn() {
        RouteFollower f = eastThenSouth();
        f.update(90, 0);
        Guidance g = f.update(100, 20);
        assertNull(g.turn());
        assertEquals(30, g.remaining(), EPS);
        assertEquals(28, g.target().z(), EPS);
    }

    @Test
    void lookAheadWrapsAroundTheCorner() {
        Guidance g = eastThenSouth().update(97, 0);
        assertEquals(100, g.target().x(), EPS);
        assertEquals(5, g.target().z(), EPS); // 3 blocks to the corner + 5 after it
    }

    @Test
    void progressNeverGoesBackwards() {
        RouteFollower f = eastThenSouth();
        f.update(100, 30); // on the second leg
        Guidance g = f.update(50, 0); // wandered back near the first leg
        // Still measured against the second leg: distance to (100, 0) start of leg 2 plus 50.
        assertEquals(50 + 50, g.remaining(), EPS);
    }

    @Test
    void leftTurnsAndSmallBendsAreClassified() {
        Point a = new Point(0, 0, 0);
        Point b = new Point(10, 0, 0);
        assertEquals(90, RouteFollower.turnAngle(a, b, new Point(10, 0, 10)), EPS);   // east -> south = right
        assertEquals(-90, RouteFollower.turnAngle(a, b, new Point(10, 0, -10)), EPS); // east -> north = left
        assertEquals(0, RouteFollower.turnAngle(a, b, new Point(20, 0, 0)), EPS);
    }

    @Test
    void relativeBearingMatchesMinecraftYaw() {
        // Yaw 0 faces south (+z).
        assertEquals(0, RouteFollower.relativeBearing(0, 0, 0, 0, 10), EPS);
        assertEquals(90, RouteFollower.relativeBearing(0, 0, 0, -10, 0), EPS);  // west is on your right
        assertEquals(-90, RouteFollower.relativeBearing(0, 0, 0, 10, 0), EPS);  // east is on your left
        assertEquals(180, Math.abs(RouteFollower.relativeBearing(0, 0, 0, 0, -10)), EPS);
        // Yaw 90 faces west (-x): a target to the west is straight ahead.
        assertEquals(0, RouteFollower.relativeBearing(90, 0, 0, -10, 0), EPS);
    }
}
