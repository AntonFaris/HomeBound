package com.homebound.platform.map;

import com.homebound.core.map.MapTiles;
import com.homebound.core.model.ChunkKey;
import com.homebound.platform.Ground;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.Set;

/**
 * Paints explored chunks the way a vanilla map item does (same colors, same height shading, same water
 * depth shading), one block per pixel. New chunks are painted first; chunks around the player are
 * repainted slowly in a sweep so the map catches up with anything built or dug. Each column also keeps the
 * walkable ground height (under the leaves), which pins dropped on the map use.
 */
public final class ChunkPainter {
    private static final int NEW_PER_TICK = 2;
    private int sweep;

    /** Returns true if any chunk changed. */
    public boolean tick(MapTiles tiles, Set<Long> explored, Level level, String dim,
                        double px, double py, double pz, int radius) {
        int pcx = ChunkKey.ofBlock(px);
        int pcz = ChunkKey.ofBlock(pz);
        int refY = (int) Math.floor(py);
        boolean roofed = level.dimensionType().hasCeiling();
        boolean changed = false;

        int painted = 0;
        for (int ring = 0; ring <= radius && painted < NEW_PER_TICK; ring++) {
            for (int dx = -ring; dx <= ring && painted < NEW_PER_TICK; dx++) {
                for (int dz = -ring; dz <= ring && painted < NEW_PER_TICK; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    long key = ChunkKey.pack(pcx + dx, pcz + dz);
                    if (explored.contains(key) && tiles.get(dim, key) == null && level.hasChunk(pcx + dx, pcz + dz)) {
                        changed |= tiles.put(dim, key, paint(level, pcx + dx, pcz + dz, refY, roofed));
                        painted++;
                    }
                }
            }
        }

        int side = radius * 2 + 1;
        sweep = (sweep + 1) % (side * side);
        int cx = pcx - radius + sweep % side;
        int cz = pcz - radius + sweep / side;
        long key = ChunkKey.pack(cx, cz);
        if (explored.contains(key) && level.hasChunk(cx, cz)) {
            changed |= tiles.put(dim, key, paint(level, cx, cz, refY, roofed));
        }
        return changed;
    }

    static MapTiles.Tile paint(Level level, int cx, int cz, int refY, boolean roofed) {
        MapTiles.Tile tile = MapTiles.Tile.blank();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] column = new int[3]; // packed color, height, water depth
        int x0 = cx * 16;
        int z0 = cz * 16;
        for (int lx = 0; lx < 16; lx++) {
            // vanilla shades each pixel by comparing it with the one to its north
            int north = level.hasChunk(cx, cz - 1) ? sample(level, pos, x0 + lx, z0 - 1, refY, roofed, column)[1] : Integer.MIN_VALUE;
            for (int lz = 0; lz < 16; lz++) {
                sample(level, pos, x0 + lx, z0 + lz, refY, roofed, column);
                int colorId = column[0];
                int height = column[1];
                if (north == Integer.MIN_VALUE) {
                    north = height;
                }
                MapColor.Brightness brightness;
                boolean checker = ((lx + lz) & 1) == 1;
                if (column[2] > 0) {
                    double d = column[2] * 0.1 + (checker ? 0.2 : 0);
                    brightness = d < 0.5 ? MapColor.Brightness.HIGH : d > 0.9 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                } else {
                    double d = (height - north) * 0.8 + ((checker ? 1 : 0) - 0.5) * 0.4;
                    brightness = d > 0.6 ? MapColor.Brightness.HIGH : d < -0.6 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                }
                int i = lz * 16 + lx;
                tile.colors()[i] = colorId == 0 ? 0 : MapColor.byId(colorId).getPackedId(brightness);
                tile.heights()[i] = (short) (roofed ? height : Ground.surface(level, x0 + lx, z0 + lz));
                north = height;
            }
        }
        return tile;
    }

    private static int[] sample(Level level, BlockPos.MutableBlockPos pos, int x, int z, int refY, boolean roofed, int[] out) {
        out[0] = 0;
        out[2] = 0;
        int min = level.getMinBuildHeight();
        int y;
        if (roofed) {
            // under a roof there's no "top": map the floor at the player's height, like a cave slice
            y = refY + 1;
            for (int up = 0; up < 8 && isSolid(level, pos, x, y, z); up++) {
                y++;
            }
            int stop = Math.max(min, y - 32);
            while (y > stop && level.getBlockState(pos.set(x, y, z)).getMapColor(level, pos) == MapColor.NONE) {
                y--;
            }
        } else {
            y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            while (y > min && level.getBlockState(pos.set(x, y, z)).getMapColor(level, pos) == MapColor.NONE) {
                y--;
            }
        }
        BlockState state = level.getBlockState(pos.set(x, y, z));
        MapColor color = state.getMapColor(level, pos);
        out[1] = y + 1;
        if (color == MapColor.NONE) {
            return out;
        }
        out[0] = color.id;
        if (!state.getFluidState().isEmpty()) {
            int depth = 0;
            while (depth < 16 && y - depth > min && !level.getBlockState(pos.set(x, y - depth, z)).getFluidState().isEmpty()) {
                depth++;
            }
            out[2] = depth;
        }
        return out;
    }

    private static boolean isSolid(Level level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        pos.set(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
