package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.config.HomeBoundConfig;
import com.homebound.core.NavSession;
import com.homebound.core.model.NavData;
import com.homebound.core.storage.NavDataStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.nio.file.Path;

/**
 * Bridges Forge client events to the pure-Java {@link NavSession}. Only loaded on the client.
 * Every handler is wrapped so a HomeBound bug can never crash the game.
 */
public final class ClientEvents {
    /** Wait this long after joining before reading the world spawn (the spawn packet comes after login). */
    private static final int ORIGIN_DELAY_TICKS = 20;
    /** Wait this long after a respawn for the server to place the player before checking the Home pin. */
    private static final int RESPAWN_CHECK_DELAY_TICKS = 10;
    private static final long BREADCRUMB_SAVE_INTERVAL_MS = 30_000;

    private static ClientEvents instance;

    private final SpawnPointDetector spawnDetector = new SpawnPointDetector();
    private NavDataStore store;
    private NavSession session;
    private int ticksSinceLogin;
    private boolean originChecked;
    private int respawnCheckIn = -1;
    private boolean breadcrumbsDirty;
    private long lastBreadcrumbSave;

    private ClientEvents() {
    }

    public static void init() {
        if (instance == null) {
            instance = new ClientEvents();
            MinecraftForge.EVENT_BUS.register(instance);
        }
    }

    /** The current world's session, or null when not in a world. For the Phase 2+ UI. */
    public static NavSession session() {
        return instance == null ? null : instance.session;
    }

    @SubscribeEvent
    public void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        try {
            closeSession();
            Path file = StorageLocator.resolve(Minecraft.getInstance());
            NavDataStore newStore = new NavDataStore(file);
            NavData data = newStore.load();
            store = newStore;
            session = new NavSession(data,
                    HomeBoundConfig.BREADCRUMB_SPACING::get,
                    HomeBoundConfig.BREADCRUMB_CAP::get,
                    () -> newStore.saveAsync(data));
            ticksSinceLogin = 0;
            originChecked = false;
            respawnCheckIn = -1;
            breadcrumbsDirty = false;
            lastBreadcrumbSave = System.currentTimeMillis();
            spawnDetector.reset();
            HomeBound.LOGGER.info("HomeBound data: {} ({} pins)", file, data.pins().size());
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound failed to start for this world; navigation is disabled", e);
            session = null;
            store = null;
        }
    }

    @SubscribeEvent
    public void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        closeSession();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || session == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        try {
            ticksSinceLogin++;
            if (!originChecked && ticksSinceLogin >= ORIGIN_DELAY_TICKS) {
                originChecked = true;
                var spawn = mc.level.getLevelData();
                if (session.ensureWorldOrigin(spawn.getXSpawn(), spawn.getYSpawn(), spawn.getZSpawn())) {
                    HomeBound.LOGGER.info("Saved World Origin at {}, {}, {}", spawn.getXSpawn(), spawn.getYSpawn(), spawn.getZSpawn());
                }
            }

            String dimension = mc.level.dimension().location().toString();
            if (session.tracker().onPosition(dimension, player.getX(), player.getY(), player.getZ())) {
                breadcrumbsDirty = true;
            }

            if (respawnCheckIn >= 0 && respawnCheckIn-- == 0) {
                session.checkHomeAfterRespawn(dimension, player.getX(), player.getZ());
            }

            long now = System.currentTimeMillis();
            if (breadcrumbsDirty && now - lastBreadcrumbSave >= BREADCRUMB_SAVE_INTERVAL_MS) {
                saveNow(now);
            }
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound tick failed", e);
        }
    }

    /** Fires on respawn and on dimension change; either way the trail gets a gap. */
    @SubscribeEvent
    public void onPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        if (session == null) {
            return;
        }
        session.tracker().breakSegment();
        LocalPlayer old = event.getOldPlayer();
        if (old != null && old.isDeadOrDying()) {
            respawnCheckIn = RESPAWN_CHECK_DELAY_TICKS;
        }
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (session == null || !event.getLevel().isClientSide() || event.getEntity() != Minecraft.getInstance().player) {
            return;
        }
        try {
            spawnDetector.onRightClickBlock(event.getLevel(), event.getPos(), event.getLevel().getBlockState(event.getPos()));
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound bed/anchor detection failed", e);
        }
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (session == null || !event.isSystem() || mc.level == null) {
            return;
        }
        try {
            spawnDetector.onSystemMessage(event.getMessage(), mc.level.getGameTime()).ifPresent(spawn -> {
                session.upsertHome(spawn.dimension(), spawn.pos().getX(), spawn.pos().getY(), spawn.pos().getZ());
                HomeBound.LOGGER.info("Home / Respawn set to {} in {}", spawn.pos().toShortString(), spawn.dimension());
            });
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound respawn detection failed", e);
        }
    }

    private void saveNow(long now) {
        store.saveAsync(session.data());
        breadcrumbsDirty = false;
        lastBreadcrumbSave = now;
    }

    private void closeSession() {
        if (session != null && store != null) {
            try {
                store.saveSync(session.data());
            } catch (Exception e) {
                HomeBound.LOGGER.error("HomeBound failed to save on logout", e);
            }
        }
        if (store != null) {
            store.close();
        }
        session = null;
        store = null;
    }
}
