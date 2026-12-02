package com.homebound.core;

import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.model.PinType;
import com.homebound.core.route.Point;
import com.homebound.core.route.Route;
import com.homebound.core.route.TerrainGrid;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavSessionTest {
    private static final String OW = "minecraft:overworld";

    private NavSession session;
    private int saves;

    @BeforeEach
    void setUp() {
        saves = 0;
        session = new NavSession(new NavData(), () -> 10, () -> 2000, () -> 4, () -> saves++);
    }

    @Test
    void worldOriginIsCreatedOnceAndNeverMoves() {
        assertTrue(session.ensureWorldOrigin(100, 70, -50));
        assertFalse(session.ensureWorldOrigin(0, 0, 0));
        Pin origin = session.find(PinType.WORLD_ORIGIN).orElseThrow();
        assertEquals(100, origin.x());
        assertEquals(OW, origin.dimension());
        assertEquals(1, session.pins().size());
        assertEquals(1, saves);
    }

    @Test
    void homeIsCreatedThenMoved() {
        session.ensureWorldOrigin(0, 64, 0);
        Pin first = session.upsertHome(OW, 5, 64, 5);
        Pin second = session.upsertHome("minecraft:the_nether", 7, 80, 7);
        assertEquals(first.id(), second.id(), "same pin is updated, not duplicated");
        assertEquals(2, session.pins().size());
        assertEquals("minecraft:the_nether", second.dimension());
        assertEquals(PinType.HOME_RESPAWN, session.pins().get(1).type());
        assertEquals(3, saves, "every pin change is saved immediately");
    }

    @Test
    void respawnAwayFromHomeMarksItStaleAndBackClearsIt() {
        session.upsertHome(OW, 100, 64, 100);
        assertTrue(session.checkHomeAfterRespawn(OW, 0, 0));
        assertTrue(session.find(PinType.HOME_RESPAWN).orElseThrow().stale());
        assertFalse(session.checkHomeAfterRespawn(OW, 0, 0), "no change, no save");
        assertTrue(session.checkHomeAfterRespawn(OW, 101, 99));
        assertFalse(session.find(PinType.HOME_RESPAWN).orElseThrow().stale());

        session.upsertHome(OW, 100, 64, 100);
        assertTrue(session.checkHomeAfterRespawn("minecraft:the_nether", 100, 100), "wrong dimension is stale");
    }

    @Test
    void lockedPinsCannotBeDeletedOrRenamed() {
        session.ensureWorldOrigin(0, 64, 0);
        Pin home = session.upsertHome(OW, 5, 64, 5);
        String originId = session.find(PinType.WORLD_ORIGIN).orElseThrow().id();

        assertFalse(session.removePin(originId));
        assertFalse(session.removePin(home.id()));
        assertFalse(session.renamePin(home.id(), "Not home"));
        assertTrue(session.recolorPin(home.id(), PinColors.BLUE));
        assertEquals(2, session.pins().size());
    }

    @Test
    void customPinsGetDefaultNamesAndCanBeEditedAndDeleted() {
        Pin a = session.addCustomPin("", OW, 1, 2, 3, PinColors.RED);
        Pin b = session.addCustomPin("   ", OW, 1, 2, 3, PinColors.RED);
        Pin c = session.addCustomPin("  Village  ", OW, 1, 2, 3, PinColors.RED);
        assertEquals("Saved Pin 1", a.name());
        assertEquals("Saved Pin 2", b.name());
        assertEquals("Village", c.name());

        assertTrue(session.renamePin(a.id(), "Farm"));
        assertFalse(session.renamePin(a.id(), " "));
        assertEquals("Farm", a.name());
        assertTrue(session.removePin(b.id()));
        assertEquals(2, session.pins().size());
    }

    @Test
    void searchFiltersByDimensionAndNameIgnoringCase() {
        session.ensureWorldOrigin(0, 64, 0);
        session.addCustomPin("Village", OW, 1, 2, 3, PinColors.RED);
        session.addCustomPin("Iron Farm", OW, 1, 2, 3, PinColors.RED);
        session.addCustomPin("Fortress", "minecraft:the_nether", 1, 2, 3, PinColors.RED);

        assertEquals(3, session.searchPins(OW, "").size(), "blank matches every overworld pin");
        assertEquals(1, session.searchPins(OW, "  vILL ").size());
        assertEquals("World Origin", session.searchPins(OW, "origin").get(0).name());
        assertEquals(0, session.searchPins(OW, "fortress").size(), "other dimensions are hidden");
        assertEquals(1, session.pinsIn("minecraft:the_nether").size());
    }

    @Test
    void routesOnlyGoToPinsInTheSameDimension() {
        Pin farm = session.addCustomPin("Farm", OW, 30, 64, 40, PinColors.RED);
        Pin fort = session.addCustomPin("Fort", "minecraft:the_nether", 0, 64, 0, PinColors.RED);
        Point start = new Point(0.5, 64, 0.5);

        Route route = session.planRoute(farm.id(), OW, start).orElseThrow();
        assertEquals(farm.id(), route.pinId());
        assertEquals(50, route.length(), 1.0); // no trail yet: straight line to the block centre
        assertTrue(session.planRoute(fort.id(), OW, start).isEmpty());
        assertTrue(session.planRoute("missing", OW, start).isEmpty());
    }

    @Test
    void startCancelAndDeletingTheDestinationEndTheRoute() {
        Pin farm = session.addCustomPin("Farm", OW, 30, 64, 40, PinColors.RED);
        Pin other = session.addCustomPin("Other", OW, 5, 64, 5, PinColors.RED);
        Route route = session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow();

        session.startRoute(route);
        assertNotNull(session.activeRoute());
        assertTrue(session.cancelRoute());
        assertNull(session.activeRoute());
        assertFalse(session.cancelRoute(), "nothing to cancel");

        session.startRoute(route);
        session.removePin(other.id());
        assertNotNull(session.activeRoute(), "deleting another pin keeps the route");
        session.removePin(farm.id());
        assertNull(session.activeRoute(), "deleting the destination cancels it");
    }

    @Test
    void suggestedNameAndColorAdvanceWithEachPin() {
        assertEquals("Saved Pin 1", session.suggestedName());
        int first = session.suggestedColor();
        session.addCustomPin("", OW, 0, 0, 0, first);
        assertEquals("Saved Pin 2", session.suggestedName());
        assertNotEquals(first, session.suggestedColor());
    }

    @Test
    void walkingMoreThanTenBlocksOffTheRouteReroutesFromThePlayer() {
        Pin farm = session.addCustomPin("Farm", OW, 100, 64, 0, PinColors.RED);
        session.startRoute(session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());

        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(50, 64, 8)), "8 off: keep the route");
        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute("minecraft:the_nether", new Point(50, 64, 90)),
                "other dimension: ignored");
        assertEquals(NavSession.RouteUpdate.REROUTED, session.updateRoute(OW, new Point(50, 64, 20)));
        Route fresh = session.activeRoute().route();
        assertEquals(50, fresh.start().x(), 1e-9);
        assertEquals(20, fresh.start().z(), 1e-9);
        assertEquals(farm.id(), fresh.pinId());
        assertTrue(session.activeRoute().latest().offRoute() < 1e-9, "guidance refreshed from the new route");
    }

    @Test
    void comingWithinThreeBlocksOfThePinArrivesAndEndsTheRoute() {
        Pin farm = session.addCustomPin("Farm", OW, 100, 64, 0, PinColors.RED);
        session.startRoute(session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());

        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(96.5, 64, 0.5)), "4 blocks away");
        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(99, 75, 0.5)), "on the surface 11 above");
        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(99, 55, 0.5)), "in a cave 9 below");
        assertNotNull(session.activeRoute());
        assertEquals(NavSession.RouteUpdate.ARRIVED, session.updateRoute(OW, new Point(98, 67, 0.5)));
        assertNull(session.activeRoute());
        assertNull(session.data().activeRoutePinId(), "arrived routes don't come back after rejoining");
        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(98, 67, 0.5)), "nothing active");
    }

    @Test
    void aStartedRouteIsSavedAndResumesAfterRejoining() {
        Pin farm = session.addCustomPin("Farm", OW, 100, 64, 0, PinColors.RED);
        int before = saves;
        session.startRoute(session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());
        assertEquals(farm.id(), session.data().activeRoutePinId());
        assertEquals(before + 1, saves, "saved immediately");

        // Rejoin: a new session over the same data, standing somewhere else.
        NavSession rejoined = new NavSession(session.data(), () -> 10, () -> 2000, () -> 4, () -> saves++);
        assertNull(rejoined.activeRoute());
        assertTrue(rejoined.resumeRoute("minecraft:the_nether", new Point(5, 64, 5)).isEmpty(), "waits for the pin's dimension");
        assertEquals(farm.id(), rejoined.resumeRoute(OW, new Point(40, 64, 30)).orElseThrow().id());
        assertEquals(40, rejoined.activeRoute().route().start().x(), 1e-9, "planned from where the player is");
        assertTrue(rejoined.resumeRoute(OW, new Point(40, 64, 30)).isEmpty(), "already running");

        assertTrue(rejoined.cancelRoute());
        assertNull(rejoined.data().activeRoutePinId(), "cancelled routes are forgotten");
    }

    @Test
    void aSavedRouteToADeletedPinIsForgotten() {
        Pin farm = session.addCustomPin("Farm", OW, 100, 64, 0, PinColors.RED);
        session.startRoute(session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow());
        assertTrue(session.removePin(farm.id()));
        assertNull(session.activeRoute());
        assertNull(session.data().activeRoutePinId());

        session.data().setActiveRoutePinId("missing");
        assertTrue(session.resumeRoute(OW, new Point(0, 64, 0)).isEmpty());
        assertNull(session.data().activeRoutePinId());
    }

    @Test
    void turningGuidanceOffEndsTheRouteAndBlocksNewOnes() {
        Pin farm = session.addCustomPin("Farm", OW, 100, 64, 0, PinColors.RED);
        Route route = session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).orElseThrow();
        session.startRoute(route);

        assertTrue(session.setGuidanceAllowed(false), "the active route was ended");
        assertNull(session.activeRoute());
        assertFalse(session.guidanceAllowed());
        assertTrue(session.planRoute(farm.id(), OW, new Point(0.5, 64, 0.5)).isEmpty());
        assertNull(session.startRoute(route));
        assertNull(session.activeRoute());

        assertFalse(session.setGuidanceAllowed(true));
        assertNotNull(session.startRoute(route));
    }

    private static final String NETHER = "minecraft:the_nether";

    @Test
    void portalTripsAreRememberedOncePerPairOfPortals() {
        assertTrue(session.recordPortal(OW, 100, 64, 0, NETHER, 12, 64, 0));
        assertTrue(session.recordPortal(NETHER, 14, 64, 2, OW, 101, 64, 1), "the way back through the same portals");
        assertEquals(1, session.data().portals().size(), "same pair, either direction: replaced, not added");
        assertFalse(session.recordPortal(OW, 0, 64, 0, OW, 500, 64, 0), "same dimension is a teleport, not a portal");
        assertTrue(session.recordPortal(OW, 900, 64, 0, NETHER, 112, 64, 0));
        assertEquals(2, session.data().portals().size());
        assertEquals(4, session.portalsIn(OW).size() + session.portalsIn(NETHER).size(), "both ends of both trips");
        for (int i = 0; i < NavSession.MAX_PORTALS + 5; i++) {
            session.recordPortal(OW, i * 1000, 64, 0, NETHER, i * 125, 64, 0);
        }
        assertEquals(NavSession.MAX_PORTALS, session.data().portals().size());
    }

    @Test
    void aPinInAnotherDimensionIsReachedThroughAKnownPortal() {
        Pin fortress = session.addCustomPin("Fortress", NETHER, 50, 64, 0, PinColors.RED);
        Point start = new Point(0.5, 64, 0.5);
        assertTrue(session.planRoute(fortress.id(), OW, start).isEmpty(), "no portal known yet");

        session.recordPortal(OW, 100, 64, 0, NETHER, 12, 64, 0);
        Route toPortal = session.planRoute(fortress.id(), OW, start).orElseThrow();
        assertTrue(toPortal.viaPortal());
        assertEquals(OW, toPortal.dimension());
        assertEquals(100.5, toPortal.end().x(), 1e-9);

        session.startRoute(toPortal);
        assertEquals(NavSession.RouteUpdate.NONE, session.updateRoute(OW, new Point(100.5, 64, 0.5)),
                "standing in the portal is not arriving");
        assertNotNull(session.activeRoute());

        assertEquals(NavSession.RouteUpdate.NEXT_LEG, session.updateRoute(NETHER, new Point(12.5, 64, 0.5)));
        Route next = session.activeRoute().route();
        assertFalse(next.viaPortal());
        assertEquals(NETHER, next.dimension());
        assertEquals(50.5, next.end().x(), 1e-9);
        assertEquals(NavSession.RouteUpdate.ARRIVED, session.updateRoute(NETHER, new Point(50, 64, 0.5)));
    }

    @Test
    void portalsWorkBothWaysAndTheShortestTotalWins() {
        Pin home = session.addCustomPin("Base", OW, 1000, 64, 0, PinColors.RED);
        session.recordPortal(OW, 0, 64, 0, NETHER, 0, 64, 0);       // near the player, far from the pin
        session.recordPortal(OW, 990, 64, 0, NETHER, 124, 64, 0);   // a bit further, but right by the pin
        Route route = session.planRoute(home.id(), NETHER, new Point(60.5, 64, 0.5)).orElseThrow();
        assertTrue(route.viaPortal());
        assertEquals(124.5, route.end().x(), 1e-9, "the portal that comes out next to the pin");
    }

    @Test
    void otherDimensionsAreSearchedSeparately() {
        session.addCustomPin("Farm", OW, 0, 64, 0, PinColors.RED);
        session.addCustomPin("Fortress", NETHER, 0, 64, 0, PinColors.RED);
        session.addCustomPin("Bastion farm", NETHER, 0, 64, 0, PinColors.RED);
        assertEquals(2, session.searchPinsElsewhere(OW, "").size());
        assertEquals(1, session.searchPinsElsewhere(OW, "FARM").size());
        assertEquals("Farm", session.searchPinsElsewhere(NETHER, "farm").get(0).name());
    }

    @Test
    void routesUseTheTerrainSourceWhenThereIsOne() {
        Pin farm = session.addCustomPin("Farm", OW, 15, 64, 0, PinColors.RED);
        session.setTerrainSource((dim, center) -> {
            TerrainGrid grid = new TerrainGrid(-30, -30, 61);
            for (int x = -30; x <= 30; x++) {
                for (int z = -30; z <= 30; z++) {
                    grid.set(x, z, 64, x == 0 && Math.abs(z) <= 10 ? TerrainGrid.BLOCKED : TerrainGrid.GROUND);
                }
            }
            return grid;
        });
        Route route = session.planRoute(farm.id(), OW, new Point(-15.5, 64, 0.5)).orElseThrow();
        assertTrue(route.points().size() > 2, "bent around the lava");
        assertTrue(route.points().stream().anyMatch(p -> Math.abs(p.z()) > 10));
    }
}
