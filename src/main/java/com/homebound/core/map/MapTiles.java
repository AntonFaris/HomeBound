package com.homebound.core.map;

import com.homebound.core.model.ChunkKey;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Block-level map data for explored chunks, kept the same way a vanilla map item keeps it: one packed
 * map color byte per column (color id * 4 + brightness), plus the column's ground height.
 * The map screen draws these in 8 x 8 chunk regions (128 x 128 pixels, the size of a vanilla map).
 */
public final class MapTiles {
    public static final int REGION_CHUNKS = 8;
    public static final int REGION_PIXELS = REGION_CHUNKS * 16;
    public static final int NO_HEIGHT = Integer.MIN_VALUE;

    private final Map<String, Map<Long, Tile>> tiles = new HashMap<>();
    private final Map<String, Map<Long, Integer>> regionStamps = new HashMap<>();
    private boolean dirty;

    /** One chunk: 256 columns indexed by {@code localZ * 16 + localX}. */
    public record Tile(byte[] colors, short[] heights) {
        public Tile {
            if (colors.length != 256 || heights.length != 256) {
                throw new IllegalArgumentException("a tile is 16 x 16");
            }
        }

        public static Tile blank() {
            return new Tile(new byte[256], new short[256]);
        }
    }

    public Tile get(String dim, long chunk) {
        Map<Long, Tile> byChunk = tiles.get(dim);
        return byChunk == null ? null : byChunk.get(chunk);
    }

    public Map<Long, Tile> in(String dim) {
        return Collections.unmodifiableMap(tiles.getOrDefault(dim, Map.of()));
    }

    public Set<String> dimensions() {
        return Collections.unmodifiableSet(tiles.keySet());
    }

    /** Stores a painted chunk. Returns false (and changes nothing) if it looks exactly the same as before. */
    public boolean put(String dim, long chunk, Tile tile) {
        Map<Long, Tile> byChunk = tiles.computeIfAbsent(dim, d -> new HashMap<>());
        Tile old = byChunk.get(chunk);
        if (old != null && Arrays.equals(old.colors(), tile.colors())
                && Arrays.equals(old.heights(), tile.heights())) {
            return false;
        }
        byChunk.put(chunk, tile);
        regionStamps.computeIfAbsent(dim, d -> new HashMap<>()).merge(regionOf(chunk), 1, Integer::sum);
        dirty = true;
        return true;
    }

    /** Changes every time a chunk inside the region is repainted; the screen re-uploads its texture then. */
    public int stamp(String dim, long region) {
        Map<Long, Integer> stamps = regionStamps.get(dim);
        return stamps == null ? 0 : stamps.getOrDefault(region, 0);
    }

    /** Ground height of a block column, or {@link #NO_HEIGHT} if that chunk was never painted. */
    public int height(String dim, int blockX, int blockZ) {
        Tile tile = get(dim, ChunkKey.pack(ChunkKey.ofBlock(blockX), ChunkKey.ofBlock(blockZ)));
        return tile == null ? NO_HEIGHT : tile.heights()[Math.floorMod(blockZ, 16) * 16 + Math.floorMod(blockX, 16)];
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markSaved() {
        dirty = false;
    }

    public static long regionOf(long chunk) {
        return ChunkKey.pack(Math.floorDiv(ChunkKey.x(chunk), REGION_CHUNKS), Math.floorDiv(ChunkKey.z(chunk), REGION_CHUNKS));
    }
}
