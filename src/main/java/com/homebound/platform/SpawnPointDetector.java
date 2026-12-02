package com.homebound.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.Optional;

/**
 * Works out when the player sets a new respawn point, using only what the client can see.
 * There is no client-side "spawn point set" event, so we combine two signals:
 * the player right-clicks a bed or respawn anchor, then the server sends the
 * "Respawn point set" system message ({@code block.minecraft.set_spawn}).
 */
final class SpawnPointDetector {
    static final String SET_SPAWN_KEY = "block.minecraft.set_spawn";
    /** The message must arrive within this many game ticks of the click. */
    private static final long CLICK_WINDOW_TICKS = 100;

    record SpawnBlock(String dimension, BlockPos pos) {
    }

    private SpawnBlock lastClicked;
    private long lastClickedAt;

    void onRightClickBlock(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof BedBlock) {
            // Beds are two blocks; the server stores the head as the respawn position.
            BlockPos head = state.getValue(BedBlock.PART) == BedPart.FOOT
                    ? pos.relative(state.getValue(BedBlock.FACING))
                    : pos;
            remember(level, head);
        } else if (state.getBlock() instanceof RespawnAnchorBlock) {
            remember(level, pos);
        }
    }

    /** @return the bed / anchor that was just set as the respawn point, if this message confirms one */
    Optional<SpawnBlock> onSystemMessage(Component message, long gameTime) {
        if (lastClicked == null || !isSetSpawnMessage(message)) {
            return Optional.empty();
        }
        if (gameTime - lastClickedAt > CLICK_WINDOW_TICKS || gameTime < lastClickedAt) {
            lastClicked = null;
            return Optional.empty();
        }
        SpawnBlock result = lastClicked;
        lastClicked = null;
        return Optional.of(result);
    }

    void reset() {
        lastClicked = null;
    }

    private void remember(Level level, BlockPos pos) {
        lastClicked = new SpawnBlock(level.dimension().location().toString(), pos.immutable());
        lastClickedAt = level.getGameTime();
    }

    private static boolean isSetSpawnMessage(Component message) {
        return message.getContents() instanceof TranslatableContents tc && SET_SPAWN_KEY.equals(tc.getKey());
    }
}
