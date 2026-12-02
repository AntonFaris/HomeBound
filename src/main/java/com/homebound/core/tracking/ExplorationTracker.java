package com.homebound.core.tracking;

import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.NavData;

import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Marks chunks as explored as the player moves (FR-06 fog of war). Every chunk within
 * {@code radius} chunks (a circle) of the player's chunk counts as explored. Work is only
 * done when the player enters a new chunk.
 */
public final class ExplorationTracker {
    private final NavData data;
    private final IntSupplier radius;

    private String lastDimension;
    private int lastChunkX;
    private int lastChunkZ;
    private int lastRadius = -1;

    public ExplorationTracker(NavData data, IntSupplier radius) {
        this.data = data;
        this.radius = radius;
    }

    /** @return true if any new chunk was marked explored (the data changed) */
    public boolean onPosition(String dimension, double x, double z) {
        int cx = ChunkKey.ofBlock(x);
        int cz = ChunkKey.ofBlock(z);
        int r = Math.max(0, radius.getAsInt());
        if (dimension.equals(lastDimension) && cx == lastChunkX && cz == lastChunkZ && r == lastRadius) {
            return false;
        }
        lastDimension = dimension;
        lastChunkX = cx;
        lastChunkZ = cz;
        lastRadius = r;

        Set<Long> explored = data.explored(dimension);
        boolean changed = false;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz <= r * r) {
                    changed |= explored.add(ChunkKey.pack(cx + dx, cz + dz));
                }
            }
        }
        return changed;
    }
}
