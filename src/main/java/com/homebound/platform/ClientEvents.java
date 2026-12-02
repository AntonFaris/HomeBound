package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.config.HomeBoundConfig;
import com.homebound.core.NavSession;
import com.homebound.core.model.NavData;
import com.homebound.core.storage.NavDataStore;
import com.homebound.core.route.RouteFollower;
import com.homebound.platform.ui.MapScreen;
import com.homebound.platform.ui.RouteHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.nio.file.Path;

/**
 * Bridges Forge client events to the pure-Java {@link NavSession}. Only loaded on the client.
 * Every handler is wrapped so a HomeBound bug can never crash the game.
 */
public final class ClientEvents {
    /** Wait this long after joining before reading the world spawn (the spawn packet comes after login). */
    private static final int SETTLE_TICKS = 20;
    /** If the server never sends a real spawn point, accept whatever we have after this long (60 s). */
    private static final int ORIGIN_TIMEOUT_TICKS = 1200;
    /** Breadcrumbs and explored chunks are saved at most this often (pin changes are saved immediately). */
    private static final long TRACKING_SAVE_INTERVAL_MS = 30_000;

    private static ClientEvents instance;

    private final SpawnPointDetector spawnDetector = new SpawnPointDetector();
    private NavDataStore store;
    private NavSession session;
    private int ticksSinceLogin;
    /** Ticks since the last login or respawn / dimension change; see {@link #isSettled}. */
    private int ticksSinceReset;
    private boolean originChecked;
    private boolean pendingRespawnCheck;
    private boolean trackingDirty;
    private long lastTrackingSave;

    private ClientEvents() {
    }

    public static void init(IEventBus modBus) {
        if (instance == null) {
            instance = new ClientEvents();
            MinecraftForge.EVENT_BUS.register(instance);
            MinecraftForge.EVENT_BUS.register(new RouteLineRenderer());
            modBus.addListener(KeyBindings::onRegister);
            modBus.addListener(ClientEvents::onRegisterOverlays);
        }
    }

    /** The current world's session, or null when not in a world. Used by the HUD and route line. */
    public static NavSession session() {
        return instance == null ? null : instance.session;
    }

    private static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("route_hud", RouteHud::render);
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
                    HomeBoundConfig.EXPLORE_RADIUS::get,
                    () -> newStore.saveAsync(data));
            ticksSinceLogin = 0;
            ticksSinceReset = 0;
            originChecked = false;
            pendingRespawnCheck = false;
            trackingDirty = false;
            lastTrackingSave = System.currentTimeMillis();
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
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }
        try {
            while (KeyBindings.OPEN_MAP.consumeClick()) {
                if (mc.screen == null) {
                    mc.setScreen(new MapScreen(session));
                }
            }

            ticksSinceLogin++;
            ticksSinceReset++;
            if (isSettled(mc, player)) {
                if (!originChecked) {
                    checkWorldOrigin(level);
                }

                String dimension = level.dimension().location().toString();
                if (session.tracker().onPosition(dimension, player.getX(), player.getY(), player.getZ())) {
                    trackingDirty = true;
                }
                if (session.exploration().onPosition(dimension, player.getX(), player.getZ())) {
                    trackingDirty = true;
                }

                // FR-05: refresh the HUD guidance for the active route (only in its dimension).
                RouteFollower route = session.activeRoute();
                if (route != null && route.route().dimension().equals(dimension)) {
                    route.update(player.getX(), player.getZ());
                }

                if (pendingRespawnCheck) {
                    pendingRespawnCheck = false;
                    session.checkHomeAfterRespawn(dimension, player.getX(), player.getZ());
                }
            }

            long now = System.currentTimeMillis();
            if (trackingDirty && now - lastTrackingSave >= TRACKING_SAVE_INTERVAL_MS) {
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
        ticksSinceReset = 0;
        if (event.getOldPlayer().isDeadOrDying()) {
            pendingRespawnCheck = true;
        }
    }

    /**
     * After login, respawn or a dimension change the client briefly holds the player at a
     * placeholder position until the server sends the real one. Nothing is tracked or checked
     * until the player has actually been placed.
     */
    private boolean isSettled(Minecraft mc, LocalPlayer player) {
        return ticksSinceReset >= SETTLE_TICKS
                && !(mc.screen instanceof ReceivingLevelScreen)
                && !(player.getX() == 0.0 && player.getY() == 0.0 && player.getZ() == 0.0);
    }

    /** FR-02. The spawn point defaults to 0, 0, 0 until the server sends it, so wait for a real one. */
    private void checkWorldOrigin(ClientLevel level) {
        var spawn = level.getLevelData();
        int x = spawn.getXSpawn();
        int y = spawn.getYSpawn();
        int z = spawn.getZSpawn();
        boolean looksUnset = x == 0 && y == 0 && z == 0;
        if (looksUnset && ticksSinceLogin < ORIGIN_TIMEOUT_TICKS) {
            return; // try again next tick
        }
        originChecked = true;
        if (session.ensureWorldOrigin(x, y, z)) {
            HomeBound.LOGGER.info("Saved World Origin at {}, {}, {}", x, y, z);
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
        trackingDirty = false;
        lastTrackingSave = now;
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
