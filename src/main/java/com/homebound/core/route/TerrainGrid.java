package com.homebound.core.route;

import java.util.Arrays;

/**
 * A snapshot of the ground around the player, one cell per block column (fix #10). Filled by the platform
 * layer from the loaded chunks; columns it couldn't read stay {@link #UNKNOWN}.
 */
public final class TerrainGrid {
    /** Not loaded / not read: treated as flat, walkable ground. */
    public static final byte UNKNOWN = 0;
    public static final byte GROUND = 1;
    /** Swimmable, but slow: routes avoid it when there's a reasonable way around. */
    public static final byte WATER = 2;
    /** Lava, fire, cactus, magma, powder snow...: never routed through. */
    public static final byte BLOCKED = 3;

    private final int minX;
    private final int minZ;
    private final int size;
    private final int[] heights;
    private final byte[] kinds;

    /** A {@code size} × {@code size} grid whose north-west column is (minX, minZ). */
    public TerrainGrid(int minX, int minZ, int size) {
        this.minX = minX;
        this.minZ = minZ;
        this.size = size;
        this.heights = new int[size * size];
        this.kinds = new byte[size * size];
        Arrays.fill(kinds, UNKNOWN);
    }

    /** @param height the y the player stands at on this column (the block above the ground) */
    public void set(int x, int z, int height, byte kind) {
        int i = index(x, z);
        heights[i] = height;
        kinds[i] = kind;
    }

    public boolean contains(int x, int z) {
        return x >= minX && z >= minZ && x < minX + size && z < minZ + size;
    }

    /** The kind of column (x, z); {@link #UNKNOWN} outside the grid. */
    public byte kind(int x, int z) {
        return contains(x, z) ? kinds[index(x, z)] : UNKNOWN;
    }

    /** Standing height on column (x, z); only meaningful when {@link #kind} isn't UNKNOWN. */
    public int height(int x, int z) {
        return contains(x, z) ? heights[index(x, z)] : 0;
    }

    public int minX() {
        return minX;
    }

    public int minZ() {
        return minZ;
    }

    public int size() {
        return size;
    }

    private int index(int x, int z) {
        return (z - minZ) * size + (x - minX);
    }
}
