package com.homebound.platform;

import com.homebound.core.map.MapShading;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.NavData;
import net.minecraft.core.BlockPos;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.Map;
import java.util.Set;

/**
 * Gives explored chunks near the player a terrain color for the map (one color per chunk): the average
 * vanilla map color of 16 top blocks spread over the chunk. Only loaded chunks can be sampled, so chunks
 * explored before this feature stay plain until the player comes back near them.
 */
final class TerrainSampler {
    /** Chunks sampled per tick at most (16 block lookups each), so a big first sweep doesn't cost a frame. */
    private static final int PER_TICK = 4;
    private static final int[] OFFSETS = {2, 6, 10, 14};

    private final int[] samples = new int[OFFSETS.length * OFFSETS.length];

    /**
     * Samples up to {@link #PER_TICK} explored, uncolored, loaded chunks within {@code radius} chunks of the player.
     *
     * @return true if any color was added (the data changed)
     */
    boolean sampleAround(NavData data, ClientLevel level, String dimension, double x, double z, int radius) {
        Set<Long> explored = data.exploredOrEmpty(dimension);
        if (explored.isEmpty()) {
            return false;
        }
        Map<Long, Integer> colors = data.chunkColors(dimension);
        int pcx = ChunkKey.ofBlock(x);
        int pcz = ChunkKey.ofBlock(z);
        int done = 0;
        for (int dx = -radius; dx <= radius && done < PER_TICK; dx++) {
            for (int dz = -radius; dz <= radius && done < PER_TICK; dz++) {
                long key = ChunkKey.pack(pcx + dx, pcz + dz);
                if (!explored.contains(key) || colors.containsKey(key) || !level.hasChunk(pcx + dx, pcz + dz)) {
                    continue;
                }
                colors.put(key, sample(level, pcx + dx, pcz + dz));
                done++;
            }
        }
        return done > 0;
    }

    private int sample(ClientLevel level, int cx, int cz) {
        int count = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int ox : OFFSETS) {
            for (int oz : OFFSETS) {
                int bx = cx * 16 + ox;
                int bz = cz * 16 + oz;
                pos.set(bx, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1, bz);
                BlockState state = level.getBlockState(pos);
                MapColor color = state.getMapColor(level, pos);
                if (color != MapColor.NONE) {
                    samples[count++] = color.col;
                }
            }
        }
        return MapShading.average(samples, count);
    }
}
