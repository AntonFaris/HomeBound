package com.homebound.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Where the walkable ground is in a block column. The height maps the client has count leaves, and in the
 * Nether they hit the bedrock roof, which is why the old route line could float over trees or end up in the
 * sky. Everything that needs a ground height goes through here.
 */
public final class Ground {
    private static final int MAX_DOWN = 48;

    private Ground() {
    }

    /**
     * Ground height for a column, picked near {@code refY} when the player is underground or in a dimension
     * with a roof, otherwise the open surface. Returns {@code refY} for chunks that aren't loaded.
     */
    public static int at(Level level, int x, int z, int refY, boolean underground) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return refY;
        }
        return underground ? near(level, x, z, refY) : surface(level, x, z);
    }

    /** Is this player below the open sky (caves, the Nether, the End's islands count as open)? */
    public static boolean isUnderground(Level level, double x, double y, double z) {
        if (level.dimensionType().hasCeiling()) {
            return true;
        }
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        return level.hasChunk(bx >> 4, bz >> 4) && y < surface(level, bx, bz) - 4;
    }

    /** Top of the ground under the sky, looking through trees, grass and flowers. Water counts as ground. */
    public static int surface(Level level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int bottom = Math.max(level.getMinBuildHeight(), top - MAX_DOWN);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = top - 1; y >= bottom; y--) {
            pos.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                return y + 1;
            }
            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.getCollisionShape(level, pos).isEmpty()) {
                continue;
            }
            return y + 1;
        }
        return top;
    }

    /** The floor closest to {@code refY} (a block to stand on with room above), or {@code refY} if there's none. */
    public static int near(Level level, int x, int z, int refY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int d = 0; d <= 12; d++) {
            if (standable(level, pos, x, refY - d, z)) {
                return refY - d;
            }
            if (d > 0 && d <= 4 && standable(level, pos, x, refY + d, z)) {
                return refY + d;
            }
        }
        return refY;
    }

    private static boolean standable(Level level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        if (y <= level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
            return false;
        }
        pos.set(x, y, z);
        BlockState feet = level.getBlockState(pos);
        if (!feet.getCollisionShape(level, pos).isEmpty()) {
            return false;
        }
        pos.set(x, y - 1, z);
        BlockState below = level.getBlockState(pos);
        return !below.getCollisionShape(level, pos).isEmpty() || !below.getFluidState().isEmpty();
    }
}
