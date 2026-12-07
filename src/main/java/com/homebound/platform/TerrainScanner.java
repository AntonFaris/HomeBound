package com.homebound.platform;

import com.homebound.core.route.Point;
import com.homebound.core.route.TerrainGrid;
import com.homebound.core.route.TerrainSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/**
 * Reads the ground around a point from the loaded chunks into a {@link TerrainGrid}, so the route
 * near the player goes around lava, cactus, cliffs and lakes. Only the surface is read (caves are ignored);
 * unloaded columns stay unknown. Runs only when a route is planned (Route, reroute, resume, next leg).
 */
final class TerrainScanner implements TerrainSource {
    /** Blocks around the center that are read (a 129 × 129 square). */
    static final int RADIUS = 64;
    /** How far below the top block to look through leaves and plants for the real ground. */
    private static final int MAX_SCAN_DOWN = 48;

    @Override
    public TerrainGrid around(String dimension, Point center) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().toString().equals(dimension)) {
            return null;
        }
        int cx = (int) Math.floor(center.x());
        int cz = (int) Math.floor(center.z());
        TerrainGrid grid = new TerrainGrid(cx - RADIUS, cz - RADIUS, RADIUS * 2 + 1);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // under a roof (the Nether) the height map is the bedrock ceiling, so start at the player instead
        int startY = level.dimensionType().hasCeiling() ? (int) Math.floor(center.y()) + 3 : Integer.MIN_VALUE;
        for (int x = cx - RADIUS; x <= cx + RADIUS; x++) {
            for (int z = cz - RADIUS; z <= cz + RADIUS; z++) {
                if (level.hasChunk(x >> 4, z >> 4)) {
                    scanColumn(level, grid, pos, x, z, startY);
                }
            }
        }
        return grid;
    }

    private static void scanColumn(ClientLevel level, TerrainGrid grid, BlockPos.MutableBlockPos pos, int x, int z, int startY) {
        int top = startY != Integer.MIN_VALUE ? startY : level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int bottom = Math.max(level.getMinBuildHeight(), top - MAX_SCAN_DOWN);
        for (int y = top - 1; y >= bottom; y--) {
            pos.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            if (fluid.is(FluidTags.LAVA) || isHazard(state)) {
                grid.set(x, z, y + 1, TerrainGrid.BLOCKED);
                return;
            }
            if (fluid.is(FluidTags.WATER)) {
                grid.set(x, z, y + 1, TerrainGrid.WATER);
                return;
            }
            if (state.is(BlockTags.LEAVES) || state.getCollisionShape(level, pos).isEmpty()) {
                continue; // look through leaves, grass, flowers, air under trees
            }
            grid.set(x, z, y + 1, TerrainGrid.GROUND);
            return;
        }
    }

    /** Blocks that hurt or trap the player. */
    private static boolean isHazard(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(Blocks.CACTUS)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE);
    }
}
