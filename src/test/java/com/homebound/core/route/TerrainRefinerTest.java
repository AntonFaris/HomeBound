package com.homebound.core.route;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerrainRefinerTest {
    private static final String OW = "minecraft:overworld";

    /** Flat ground at y = 64 over x, z in [-30, 30]. */
    private static TerrainGrid flat() {
        TerrainGrid grid = new TerrainGrid(-30, -30, 61);
        for (int x = -30; x <= 30; x++) {
            for (int z = -30; z <= 30; z++) {
                grid.set(x, z, 64, TerrainGrid.GROUND);
            }
        }
        return grid;
    }

    private static Route straight(double ax, double az, double bx, double bz) {
        List<Point> pts = List.of(new Point(ax, 64, az), new Point(bx, 64, bz));
        return new Route("p", OW, pts, Route.lengthOf(pts), false);
    }

    /** Every piece of the route can be walked on the grid (no lava, no cliffs, no water). */
    private static void assertWalkable(TerrainGrid grid, Route route) {
        List<Point> pts = route.points();
        for (int i = 0; i < pts.size() - 1; i++) {
            Point a = pts.get(i);
            Point b = pts.get(i + 1);
            if (!grid.contains((int) Math.floor(a.x()), (int) Math.floor(a.z()))
                    || !grid.contains((int) Math.floor(b.x()), (int) Math.floor(b.z()))) {
                continue; // outside the grid the route stays straight
            }
            assertTrue(TerrainRefiner.lineWalkable(grid, (int) Math.floor(a.x()), (int) Math.floor(a.z()),
                    (int) Math.floor(b.x()), (int) Math.floor(b.z()), false), "piece " + a + " -> " + b);
        }
    }

    @Test
    void goesAroundALavaWall() {
        TerrainGrid grid = flat();
        for (int z = -10; z <= 10; z++) {
            grid.set(0, z, 64, TerrainGrid.BLOCKED);
        }
        Route route = TerrainRefiner.refine(straight(-15.5, 0.5, 15.5, 0.5), grid);
        assertTrue(route.points().size() > 2);
        assertWalkable(grid, route);
        assertTrue(route.length() > 31, "a detour is longer than the straight 31 blocks");
        assertEquals(-15.5, route.start().x(), 1e-9);
        assertEquals(15.5, route.end().x(), 1e-9);
    }

    @Test
    void takesTheRampInsteadOfClimbingACliff() {
        TerrainGrid grid = flat();
        for (int x = 0; x <= 30; x++) {
            for (int z = -30; z <= 30; z++) {
                grid.set(x, z, 74, TerrainGrid.GROUND); // a 10-block cliff along x = 0
            }
        }
        for (int x = -10; x < 0; x++) {
            for (int z = 18; z <= 20; z++) {
                grid.set(x, z, 64 + (x + 10), TerrainGrid.GROUND); // a ramp up to the cliff top at z 18..20
            }
        }
        Route route = TerrainRefiner.refine(straight(-15.5, 0.5, 15.5, 0.5), grid);
        assertWalkable(grid, route);
        assertTrue(route.points().stream().anyMatch(p -> p.z() >= 17), "uses the ramp");
    }

    @Test
    void walkableLegsAndUnknownGroundAreLeftAlone() {
        Route route = straight(-15.5, 0.5, 15.5, 0.5);
        assertSame(route, TerrainRefiner.refine(route, flat()));
        assertSame(route, TerrainRefiner.refine(route, new TerrainGrid(-30, -30, 61)), "nothing known");
        assertSame(route, TerrainRefiner.refine(route, null));
    }

    @Test
    void onlyThePartInsideTheGridIsChangedForALongLeg() {
        TerrainGrid grid = flat();
        for (int z = -10; z <= 10; z++) {
            grid.set(5, z, 64, TerrainGrid.BLOCKED);
        }
        Route route = TerrainRefiner.refine(straight(0.5, 0.5, 500.5, 0.5), grid);
        assertEquals(500.5, route.end().x(), 1e-9, "still ends at the pin");
        assertWalkable(grid, route);
        assertTrue(route.points().size() > 3);
    }

    @Test
    void withNoWayAroundTheStraightLegStays() {
        TerrainGrid grid = flat();
        for (int z = -30; z <= 30; z++) {
            grid.set(0, z, 64, TerrainGrid.BLOCKED); // lava across the whole grid
        }
        Route route = straight(-15.5, 0.5, 15.5, 0.5);
        assertSame(route, TerrainRefiner.refine(route, grid));
    }

    @Test
    void swimsOnlyWhenGoingAroundIsMuchLonger() {
        TerrainGrid grid = flat();
        for (int x = -3; x <= 3; x++) {
            for (int z = -4; z <= 4; z++) {
                grid.set(x, z, 64, TerrainGrid.WATER); // a small pond: walk around it
            }
        }
        Route around = TerrainRefiner.refine(straight(-15.5, 0.5, 15.5, 0.5), grid);
        assertWalkable(grid, around);

        for (int x = -3; x <= 3; x++) {
            for (int z = -30; z <= 30; z++) {
                grid.set(x, z, 64, TerrainGrid.WATER); // a river across everything: swim it
            }
        }
        Route swim = TerrainRefiner.refine(straight(-15.5, 0.5, 15.5, 0.5), grid);
        assertTrue(swim.length() < 40, "crosses the river instead of failing, length " + swim.length());
        assertEquals(15.5, swim.end().x(), 1e-9);
    }
}
