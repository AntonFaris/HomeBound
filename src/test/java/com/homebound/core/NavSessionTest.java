package com.homebound.core;

import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.model.PinType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavSessionTest {
    private static final String OW = "minecraft:overworld";

    private NavData data;
    private NavSession session;
    private int saves;

    @BeforeEach
    void setUp() {
        data = new NavData();
        saves = 0;
        session = new NavSession(data, () -> 10, () -> 2000, () -> saves++);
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
}
