package com.homebound.core.map;

import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.PinColors;
import com.homebound.core.storage.MapTileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapTilesTest {
    private static final String OW = "minecraft:overworld";

    @TempDir
    Path dir;

    private static MapTiles.Tile tile(int color, int height) {
        MapTiles.Tile t = MapTiles.Tile.blank();
        for (int i = 0; i < 256; i++) {
            t.colors()[i] = (byte) color;
            t.heights()[i] = (short) height;
        }
        return t;
    }

    @Test
    void repaintingTheSameChunkOnlyCountsWhenItChanged() {
        MapTiles tiles = new MapTiles();
        long chunk = ChunkKey.pack(-1, 3);
        long region = MapTiles.regionOf(chunk);
        assertTrue(tiles.put(OW, chunk, tile(5, 64)));
        int stamp = tiles.stamp(OW, region);
        assertFalse(tiles.put(OW, chunk, tile(5, 64)), "same pixels");
        assertEquals(stamp, tiles.stamp(OW, region));
        assertTrue(tiles.put(OW, chunk, tile(6, 64)));
        assertNotEquals(stamp, tiles.stamp(OW, region));
    }

    @Test
    void regionsAreEightByEightChunks() {
        assertEquals(ChunkKey.pack(0, 0), MapTiles.regionOf(ChunkKey.pack(7, 7)));
        assertEquals(ChunkKey.pack(-1, 0), MapTiles.regionOf(ChunkKey.pack(-1, 0)));
        assertEquals(ChunkKey.pack(-1, -2), MapTiles.regionOf(ChunkKey.pack(-8, -9)));
    }

    @Test
    void heightLooksUpTheRightColumn() {
        MapTiles tiles = new MapTiles();
        MapTiles.Tile t = tile(1, 60);
        t.heights()[15 * 16 + 2] = 99; // local x 2, z 15
        tiles.put(OW, ChunkKey.pack(-1, -1), t);
        assertEquals(99, tiles.height(OW, -14, -1));
        assertEquals(60, tiles.height(OW, -1, -16));
        assertEquals(MapTiles.NO_HEIGHT, tiles.height(OW, 5, 5));
        assertEquals(MapTiles.NO_HEIGHT, tiles.height("minecraft:the_nether", -14, -1));
    }

    @Test
    void mapFileRoundTrips() {
        MapTiles tiles = new MapTiles();
        tiles.put(OW, ChunkKey.pack(2, -5), tile(33, -40));
        tiles.put("minecraft:the_nether", ChunkKey.pack(0, 0), tile(200, 31));
        Path file = dir.resolve("homebound/map.dat");
        try (MapTileStore store = new MapTileStore(file)) {
            store.saveSync(tiles);
        }
        assertFalse(tiles.isDirty());
        MapTiles loaded;
        try (MapTileStore store = new MapTileStore(file)) {
            loaded = store.load();
        }
        assertArrayEquals(tile(33, -40).colors(), loaded.get(OW, ChunkKey.pack(2, -5)).colors());
        assertEquals(-40, loaded.height(OW, 32, -80));
        assertEquals((byte) 200, loaded.get("minecraft:the_nether", 0).colors()[17]);
        assertNull(loaded.get(OW, 0));
    }

    @Test
    void brokenMapFileFallsBackToTheBackup() throws Exception {
        Path file = dir.resolve("map.dat");
        MapTiles tiles = new MapTiles();
        tiles.put(OW, ChunkKey.pack(1, 1), tile(9, 70));
        try (MapTileStore store = new MapTileStore(file)) {
            store.saveSync(tiles);
            tiles.put(OW, ChunkKey.pack(2, 2), tile(9, 70));
            store.saveSync(tiles); // first version is now map.dat.bak
        }
        Files.write(file, new byte[]{1, 2, 3});
        try (MapTileStore store = new MapTileStore(file)) {
            MapTiles loaded = store.load();
            assertEquals(70, loaded.height(OW, 16, 16));
        }
        Files.delete(dir.resolve("map.dat.bak"));
        try (MapTileStore store = new MapTileStore(file)) {
            assertTrue(store.load().dimensions().isEmpty(), "nothing readable, start blank");
        }
    }

    @Test
    void everySwatchIsADyeAndOldColorsSnapToTheNearestDye() {
        assertEquals(8, PinColors.SWATCHES.size());
        assertEquals(14, PinColors.dyeId(PinColors.RED));
        assertEquals(3, PinColors.dyeId(PinColors.LIGHT_BLUE));
        assertEquals(1, PinColors.dyeId(PinColors.ORANGE));
        assertEquals(3, PinColors.dyeId(0xFF42D4F4), "the old cyan swatch is closest to light blue");
        assertEquals(0, PinColors.dyeId(0xFFFFFFFF));
        assertEquals(15, PinColors.dyeId(0xFF000000));
    }
}
