package com.homebound.core.model;

/** Packs a chunk's (x, z) into one long so explored chunks can live in a plain {@code Set<Long>}. */
public final class ChunkKey {
    private ChunkKey() {
    }

    public static long pack(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    public static int x(long key) {
        return (int) (key >> 32);
    }

    public static int z(long key) {
        return (int) key;
    }

    /** The chunk coordinate containing a block coordinate (works for negatives too). */
    public static int ofBlock(double blockCoord) {
        return Math.floorDiv((int) Math.floor(blockCoord), 16);
    }
}
