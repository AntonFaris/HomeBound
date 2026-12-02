package com.homebound.core.route;

import com.homebound.core.model.Breadcrumb;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrailRouterTest {
    private static final String OW = "minecraft:overworld";
    private static final double EPS = 1e-6;

    /** An L-shaped trail: east along z = 0 from x = 0 to 100, then south along x = 100 to z = 100. */
    private static List<Breadcrumb> lTrail() {
        List<Breadcrumb> trail = new ArrayList<>();
        for (int x = 0; x <= 100; x += 10) {
            trail.add(new Breadcrumb(x, 64, 0, x == 0));
        }
        for (int z = 10; z <= 100; z += 10) {
            trail.add(new Breadcrumb(100, 64, z, false));
        }
        return trail;
    }

    @Test
    void noTrailMeansStraightLineFallback() {
        Route r = TrailRouter.plan("p", OW, List.of(), new Point(0, 64, 0), new Point(30, 64, 40));
        assertFalse(r.usesTrail());
        assertEquals(2, r.points().size());
        assertEquals(50, r.length(), EPS);
    }

    @Test
    void followsTheTrailAroundTheCornerAndSimplifiesIt() {
        // Start at the trail's beginning, goal at its end: the trail (200 blocks) beats the
        // penalised straight line (141 x 2 = 283).
        Route r = TrailRouter.plan("p", OW, lTrail(), new Point(0.5, 64, 0.5), new Point(100.5, 64, 100.5));
        assertTrue(r.usesTrail());
        assertEquals(200, r.length(), 1.0);
        // The straight stretches collapse to start -> corner -> end.
        assertEquals(3, r.points().size());
        assertEquals(100.5, r.points().get(1).x(), EPS);
        assertEquals(0.5, r.points().get(1).z(), EPS);
    }

    @Test
    void goesStraightWhenTheTrailIsAHugeDetour() {
        // A goal right next to the start: walking the whole L would be silly.
        Route r = TrailRouter.plan("p", OW, lTrail(), new Point(0.5, 64, 0.5), new Point(0.5, 64, 20.5));
        assertEquals(20, r.length(), 1.0);
    }

    @Test
    void crossingTrailsAreJoined() {
        // Two separate trail segments that cross near (50, 0): one east-west, one north-south.
        List<Breadcrumb> trail = new ArrayList<>();
        for (int x = 0; x <= 100; x += 10) {
            trail.add(new Breadcrumb(x, 64, 0, x == 0));
        }
        for (int z = -100; z <= 100; z += 10) {
            trail.add(new Breadcrumb(52, 64, z, z == -100));
        }
        // From the west end of the first trail to the south end of the second.
        Route r = TrailRouter.plan("p", OW, trail, new Point(0.5, 64, 0.5), new Point(52.5, 64, 100.5));
        assertTrue(r.usesTrail());
        assertTrue(r.length() < 160, "joins the second trail at the crossing, length " + r.length());
    }

    @Test
    void doesNotJoinTrailsAtDifferentHeights() {
        // A ground trail east along z = 0, and a clifftop trail 10 blocks higher heading south from
        // (100, 2). They pass 2 blocks apart at x = 100 but must not be connected. If they were, the
        // cheapest route would walk the ground trail to its end at (100, 0) and step up the cliff
        // (cost 200). Since they aren't, it cuts across off-trail instead.
        List<Breadcrumb> trail = new ArrayList<>();
        for (int x = 0; x <= 100; x += 10) {
            trail.add(new Breadcrumb(x, 64, 0, x == 0));
        }
        for (int z = 2; z <= 100; z += 10) {
            trail.add(new Breadcrumb(100, 74, z, z == 2));
        }
        Route r = TrailRouter.plan("p", OW, trail, new Point(0.5, 64, 0.5), new Point(100.5, 74, 100.5));
        for (Point p : r.points()) {
            assertFalse(p.y() == 64 && Math.abs(p.x() - 100.5) < EPS, "route climbed the cliff at " + p);
        }
        assertTrue(r.length() < 190, "took the joined detour, length " + r.length());
    }

    @Test
    void plansAFullTwoThousandCrumbTrailWellUnderOneSecond() {
        // NFR-01: a random walk filling the default 2000-checkpoint cap.
        Random random = new Random(42);
        List<Breadcrumb> trail = new ArrayList<>();
        double x = 0;
        double z = 0;
        double heading = 0;
        for (int i = 0; i < 2000; i++) {
            heading += (random.nextDouble() - 0.5) * 1.2;
            x += Math.cos(heading) * 10;
            z += Math.sin(heading) * 10;
            trail.add(new Breadcrumb((int) x, 64, (int) z, i == 0 || random.nextInt(200) == 0));
        }
        Breadcrumb last = trail.get(trail.size() - 1);
        Point goal = new Point(trail.get(0).x() + 0.5, 64, trail.get(0).z() + 0.5);

        long startNs = System.nanoTime();
        Route r = TrailRouter.plan("p", OW, trail, new Point(last.x() + 0.5, 64, last.z() + 0.5), goal);
        long ms = (System.nanoTime() - startNs) / 1_000_000;

        assertTrue(ms < 1000, "took " + ms + " ms");
        assertEquals(goal, r.end());
    }

    @Test
    void simplifyKeepsEndsAndRealCorners() {
        List<Point> pts = List.of(new Point(0, 0, 0), new Point(10, 0, 1), new Point(20, 0, 0), new Point(20, 0, 20));
        List<Point> out = TrailRouter.simplify(pts, 3.0);
        assertEquals(3, out.size());
        assertEquals(pts.get(0), out.get(0));
        assertEquals(pts.get(2), out.get(1));
        assertEquals(pts.get(3), out.get(2));
    }
}
