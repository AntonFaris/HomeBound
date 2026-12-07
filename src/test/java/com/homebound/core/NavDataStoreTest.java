package com.homebound.core;

import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.model.PinType;
import com.homebound.core.model.PortalLink;
import com.homebound.core.storage.NavDataStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavDataStoreTest {
    @TempDir
    Path dir;

    private static NavData sample() {
        NavData data = new NavData();
        data.pins().add(Pin.create(PinType.WORLD_ORIGIN, "World Origin", "minecraft:overworld", 10, 64, -20, PinColors.LIGHT_BLUE));
        Pin home = Pin.create(PinType.HOME_RESPAWN, "Home / Respawn", "minecraft:the_nether", -5, 70, 300, PinColors.ORANGE);
        home.setStale(true);
        data.pins().add(home);
        data.pins().add(Pin.create(PinType.CUSTOM, "Mine \"entrance\" ✓", "minecraft:overworld", 1, 2, 3, PinColors.RED));
        data.setNextPinNumber(4);
        data.setActiveRoutePinId(data.pins().get(2).id());
        data.portals().add(new PortalLink("minecraft:overworld", 100, 64, -5, "minecraft:the_nether", 12, 70, -1));
        data.breadcrumbs("minecraft:overworld").add(new Breadcrumb(0, 64, 0, true));
        data.breadcrumbs("minecraft:overworld").add(new Breadcrumb(10, 65, 0, false));
        return data;
    }

    @Test
    void roundTripKeepsEverything() {
        Path file = dir.resolve("homebound/nav_data.json");
        NavData original = sample();
        try (NavDataStore store = new NavDataStore(file)) {
            store.saveSync(original);
        }
        assertTrue(Files.exists(file));

        NavData loaded;
        try (NavDataStore store = new NavDataStore(file)) {
            loaded = store.load();
        }
        assertEquals(3, loaded.pins().size());
        assertEquals(4, loaded.nextPinNumber());
        assertEquals(original.activeRoutePinId(), loaded.activeRoutePinId());
        assertEquals(original.portals(), loaded.portals());
        for (int i = 0; i < 3; i++) {
            Pin a = original.pins().get(i);
            Pin b = loaded.pins().get(i);
            assertEquals(a.id(), b.id());
            assertEquals(a.type(), b.type());
            assertEquals(a.name(), b.name());
            assertEquals(a.dimension(), b.dimension());
            assertEquals(a.x(), b.x());
            assertEquals(a.y(), b.y());
            assertEquals(a.z(), b.z());
            assertEquals(a.color(), b.color());
            assertEquals(a.createdAt(), b.createdAt());
            assertEquals(a.stale(), b.stale());
        }
        assertEquals(2, loaded.breadcrumbs("minecraft:overworld").size());
        assertEquals(new Breadcrumb(10, 65, 0, false), loaded.breadcrumbs("minecraft:overworld").peekLast());
    }

    @Test
    void exploredChunksRoundTripAndNumberListsStayOnOneLine() throws Exception {
        Path file = dir.resolve("nav_data.json");
        NavData data = sample();
        data.pins().add(Pin.create(PinType.CUSTOM, "Base [1,2]", "minecraft:overworld", 0, 0, 0, PinColors.RED));
        data.explored("minecraft:overworld").add(ChunkKey.pack(-3, 7));
        data.explored("minecraft:overworld").add(ChunkKey.pack(0, 0));
        data.explored("minecraft:the_nether").add(ChunkKey.pack(12, -40));
        try (NavDataStore store = new NavDataStore(file)) {
            store.saveSync(data);
        }

        String json = Files.readString(file);
        assertTrue(json.contains("[10, 65, 0, 0]"), "breadcrumb written on one line");
        assertTrue(json.contains("[12, -40]"), "explored chunk written on one line");
        assertTrue(json.contains("[-3, 7]"));
        assertTrue(json.contains("\"Base [1,2]\""), "pin names are never reformatted");

        NavData loaded;
        try (NavDataStore store = new NavDataStore(file)) {
            loaded = store.load();
        }
        assertEquals(2, loaded.exploredOrEmpty("minecraft:overworld").size());
        assertTrue(loaded.isExplored("minecraft:overworld", -3, 7));
        assertTrue(loaded.isExplored("minecraft:the_nether", 12, -40));
        assertEquals("Base [1,2]", loaded.pins().get(3).name());
    }

    @Test
    void oldFilesWithChunkColorsStillLoad() throws Exception {
        Path file = dir.resolve("nav_data.json");
        Files.writeString(file, "{\"version\": 1, \"explored\": {\"minecraft:overworld\": [[-3, 7, 4210943], [0, 0]]}}");
        try (NavDataStore store = new NavDataStore(file)) {
            NavData loaded = store.load();
            assertTrue(loaded.isExplored("minecraft:overworld", -3, 7));
            assertTrue(loaded.isExplored("minecraft:overworld", 0, 0));
        }
    }

    @Test
    void missingFileGivesEmptyData() {
        try (NavDataStore store = new NavDataStore(dir.resolve("nope/nav_data.json"))) {
            NavData data = store.load();
            assertTrue(data.pins().isEmpty());
            assertEquals(1, data.nextPinNumber());
        }
    }

    @Test
    void corruptFileIsQuarantinedAndBackupIsUsed() throws Exception {
        Path file = dir.resolve("nav_data.json");
        NavData first = sample();
        try (NavDataStore store = new NavDataStore(file)) {
            store.saveSync(first);
            first.pins().remove(2);
            store.saveSync(first); // previous version (3 pins) becomes .bak
        }
        Files.writeString(file, "{ this is not json");

        NavData loaded;
        try (NavDataStore store = new NavDataStore(file)) {
            loaded = store.load();
        }
        assertEquals(3, loaded.pins().size(), "restored from .bak");
        assertFalse(Files.exists(file), "corrupt file moved out of the way");
        try (Stream<Path> files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("nav_data.json.corrupt-")));
        }
    }

    @Test
    void notAnObjectWithNoBackupStartsFresh() throws Exception {
        Path file = dir.resolve("nav_data.json");
        Files.writeString(file, "[1, 2, 3]");
        try (NavDataStore store = new NavDataStore(file)) {
            assertTrue(store.load().pins().isEmpty());
        }
    }

    @Test
    void oneBrokenPinIsSkippedAndTheRestAreKept() throws Exception {
        Path file = dir.resolve("nav_data.json");
        Files.writeString(file, """
                { "version": 1,
                  "pins": [
                    { "id": "a", "type": "WORLD_ORIGIN", "name": "World Origin", "dimension": "minecraft:overworld",
                      "x": 1, "y": 64, "z": 2, "color": "#FF42D4F4" },
                    { "id": "b", "type": "NOT_A_TYPE" },
                    { "id": "c", "type": "CUSTOM", "name": "Farm", "dimension": "minecraft:overworld",
                      "x": 5, "y": 64, "z": 5, "color": "#FFE6194B" },
                    { "id": "d", "type": "WORLD_ORIGIN", "name": "Second origin", "dimension": "minecraft:overworld",
                      "x": 9, "y": 64, "z": 9, "color": "#FF42D4F4" }
                  ],
                  "breadcrumbs": { "minecraft:overworld": [ [0, 64, 0, 1], "oops", [10, 64, 0, 0] ] } }
                """);

        NavData loaded;
        try (NavDataStore store = new NavDataStore(file)) {
            loaded = store.load();
        }
        assertEquals(2, loaded.pins().size(), "bad type and duplicate origin skipped");
        assertEquals("a", loaded.pins().get(0).id());
        assertEquals("c", loaded.pins().get(1).id());
        assertEquals(2, loaded.breadcrumbs("minecraft:overworld").size());

        assertTrue(Files.exists(file), "a partly broken file is loaded in place, not quarantined");
        try (Stream<Path> files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("nav_data.json.corrupt-")),
                    "original kept so skipped entries can be recovered");
        }
    }

    @Test
    void pinsThatAreNotAListAreSkippedButBreadcrumbsLoad() throws Exception {
        Path file = dir.resolve("nav_data.json");
        Files.writeString(file, """
                { "version": 1, "pins": "oops",
                  "breadcrumbs": { "minecraft:overworld": [ [0, 64, 0, 1] ] } }
                """);
        NavData loaded;
        try (NavDataStore store = new NavDataStore(file)) {
            loaded = store.load();
        }
        assertTrue(loaded.pins().isEmpty());
        assertEquals(1, loaded.breadcrumbs("minecraft:overworld").size());
    }

    @Test
    void cleanFileMakesNoCorruptCopy() throws Exception {
        Path file = dir.resolve("nav_data.json");
        try (NavDataStore store = new NavDataStore(file)) {
            store.saveSync(sample());
            store.load();
        }
        try (Stream<Path> files = Files.list(dir)) {
            assertFalse(files.anyMatch(p -> p.getFileName().toString().contains(".corrupt-")));
        }
    }

    @Test
    void noTempFileLeftBehind() {
        Path file = dir.resolve("nav_data.json");
        try (NavDataStore store = new NavDataStore(file)) {
            store.saveAsync(sample());
            store.saveAsync(sample());
        } // close() waits for queued saves
        assertTrue(Files.exists(file));
        assertFalse(Files.exists(dir.resolve("nav_data.json.tmp")));
    }
}
