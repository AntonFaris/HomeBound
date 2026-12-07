package com.homebound.core.route;

import com.homebound.core.NavSession;
import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Walks a player along planned routes tick by tick, the way the game does, and checks FR-08 holds up. */
class FollowingTheRouteTest {
    private static final String OW = "minecraft:overworld";
    private static final double TICK_STEP = 0.28; // sprinting speed per tick

    private static NavSession session() {
        return new NavSession(new NavData(), () -> 10, () -> 2000, () -> 4, () -> { });
    }

    private static void walkTrail(NavSession session, double[][] corners) {
        for (int i = 0; i < corners.length - 1; i++) {
            double[] a = corners[i];
            double[] b = corners[i + 1];
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            for (double d = 0; d <= len; d += 0.5) {
                double t = d / len;
                session.tracker().onPosition(OW, a[0] + t * (b[0] - a[0]), 64, a[1] + t * (b[1] - a[1]));
            }
        }
    }

    /** Follows the route with some sideways wobble; returns every update result along the way. */
    private static List<NavSession.RouteUpdate> follow(NavSession session, double wobble, long seed) {
        Random random = new Random(seed);
        List<NavSession.RouteUpdate> results = new ArrayList<>();
        List<Point> pts = session.activeRoute().route().points();
        double side = 0;
        for (int i = 0; i < pts.size() - 1 && session.activeRoute() != null; i++) {
            Point a = pts.get(i);
            Point b = pts.get(i + 1);
            double len = a.distanceTo(b);
            double nx = len == 0 ? 0 : -(b.z() - a.z()) / len;
            double nz = len == 0 ? 0 : (b.x() - a.x()) / len;
            for (double d = 0; d < len && session.activeRoute() != null; d += TICK_STEP) {
                side = Math.max(-wobble, Math.min(wobble, side + (random.nextDouble() - 0.5) * 0.4));
                double t = d / len;
                Point here = new Point(a.x() + t * (b.x() - a.x()) + nx * side, 64, a.z() + t * (b.z() - a.z()) + nz * side);
                results.add(session.updateRoute(OW, here));
            }
        }
        if (session.activeRoute() != null) {
            results.add(session.updateRoute(OW, pts.get(pts.size() - 1)));
        }
        return results;
    }

    @Test
    void walkingAWindingTrailBackNeverReroutesAndArrives() {
        NavSession session = session();
        double[][] trail = {{0, 0}, {80, 0}, {80, 60}, {20, 60}, {20, 120}, {140, 120}};
        walkTrail(session, trail);
        Pin camp = session.addCustomPin("Camp", OW, 140, 64, 120, PinColors.RED);
        session.startRoute(session.planRoute(camp.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());

        for (long seed = 0; seed < 5; seed++) {
            if (session.activeRoute() == null) {
                session.startRoute(session.planRoute(camp.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());
            }
            List<NavSession.RouteUpdate> results = follow(session, 4, seed);
            assertTrue(results.stream().noneMatch(r -> r == NavSession.RouteUpdate.REROUTED), "seed " + seed);
            assertEquals(NavSession.RouteUpdate.ARRIVED, results.get(results.size() - 1));
            assertNull(session.activeRoute());
        }
    }

    @Test
    void aTrailThatDoublesBackOnItselfIsFollowedToTheEnd() {
        NavSession session = session();
        // out east, then back west 6 blocks to the south: the two halves run side by side
        double[][] trail = {{0, 0}, {120, 0}, {120, 6}, {30, 6}};
        walkTrail(session, trail);
        Pin pin = session.addCustomPin("Cave", OW, 30, 64, 6, PinColors.BLUE);
        session.startRoute(session.planRoute(pin.id(), OW, new Point(119.5, 64, 0.5)).orElseThrow());

        List<NavSession.RouteUpdate> results = follow(session, 1.5, 7);
        assertTrue(results.stream().noneMatch(r -> r == NavSession.RouteUpdate.REROUTED));
        assertEquals(NavSession.RouteUpdate.ARRIVED, results.get(results.size() - 1));
    }

    @Test
    void stoppingAndTurningRoundForAFewBlocksDoesNotReroute() {
        NavSession session = session();
        Pin pin = session.addCustomPin("Far", OW, 200, 64, 0, PinColors.RED);
        session.startRoute(session.planRoute(pin.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());
        for (double x = 0.5; x < 60; x += TICK_STEP) {
            assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(x, 64, 0.5)));
        }
        for (double x = 60; x > 52; x -= TICK_STEP) {
            assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(x, 64, 0.5)), "x " + x);
        }
    }
}
