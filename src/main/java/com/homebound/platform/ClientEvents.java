package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.config.HomeBoundConfig;
import com.homebound.core.GuidancePolicy;
import com.homebound.core.NavSession;
import com.homebound.core.map.MapTiles;
import com.homebound.core.model.Pin;
import com.homebound.core.model.NavData;
import com.homebound.core.storage.MapTileStore;
import com.homebound.core.storage.NavDataStore;
import com.homebound.core.route.Point;
import com.homebound.core.route.RouteFollower;
import com.homebound.platform.map.ChunkPainter;
import com.homebound.platform.map.MapTextures;
import com.homebound.platform.map.PinLook;
import com.homebound.platform.ui.MapScreen;
import com.homebound.platform.ui.NoticeToast;
import com.homebound.platform.ui.RouteHud;
import com.homebound.platform.ui.SettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;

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
    /** Reroutes happen straight away, but the "Off route" toast shows at most this often. */
    private static final long REROUTE_TOAST_INTERVAL_MS = 5_000;

    private static ClientEvents instance;

    private final SpawnPointDetector spawnDetector = new SpawnPointDetector();
    private final ChunkPainter painter = new ChunkPainter();
    private final MapTextures mapTextures = new MapTextures();
    private final RouteLineRenderer routeLine = new RouteLineRenderer();
    private NavDataStore store;
    private NavSession session;
    private MapTileStore tileStore;
    private MapTiles tiles;
    /** FR-12: this world's name for the {@code guidance.disabledWorlds} config list. */
    private String worldKey = "";
    private int ticksSinceLogin;
    /** Ticks since the last login or respawn / dimension change; see {@link #isSettled}. */
    private int ticksSinceReset;
    private boolean originChecked;
    private boolean pendingRespawnCheck;
    private boolean trackingDirty;
    private long lastTrackingSave;
    private long lastRerouteToast;
    /** Where the player last stood (settled), to record a portal trip when the dimension changes. */
    private String lastDimension;
    private int lastX;
    private int lastY;
    private int lastZ;
    /** A death respawn into another dimension isn't a portal trip. */
    private boolean diedSinceLastPosition;

    private ClientEvents() {
    }

    public static void init(IEventBus modBus) {
        if (instance == null) {
            instance = new ClientEvents();
            MinecraftForge.EVENT_BUS.register(instance);
            MinecraftForge.EVENT_BUS.register(instance.routeLine);
            MinecraftForge.EVENT_BUS.register(new PinMarkerRenderer());
            modBus.addListener(KeyBindings::onRegister);
            modBus.addListener(ClientEvents::onRegisterOverlays);
        }
    }

    /** Puts HomeBound's {@link SettingsScreen} behind the Config button in the Mods list. */
    public static void registerConfigScreen(ModLoadingContext context) {
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new SettingsScreen(parent)));
    }

    /** FR-12: the current world's name for {@code guidance.disabledWorlds}; empty outside a world. */
    public static String worldKey() {
        return instance == null || instance.session == null ? "" : instance.worldKey;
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
            tileStore = new MapTileStore(file.resolveSibling("map.dat"));
            tiles = tileStore.load();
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
            lastRerouteToast = 0;
            lastDimension = null;
            diedSinceLastPosition = false;
            session.setTerrainSource(new TerrainScanner());
            spawnDetector.reset();
            worldKey = StorageLocator.worldKey(Minecraft.getInstance());
            session.setGuidanceAllowed(guidanceAllowedByConfig());
            HomeBound.LOGGER.info("HomeBound data: {} ({} pins), world key \"{}\", guidance {}",
                    file, data.pins().size(), worldKey, session.guidanceAllowed() ? "on" : "off");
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
                    mc.setScreen(new MapScreen(session, tiles, mapTextures));
                }
            }

            ticksSinceLogin++;
            ticksSinceReset++;
            checkGuidanceSetting();
            if (isSettled(mc, player)) {
                if (!originChecked) {
                    checkWorldOrigin(level);
                }

                String dimension = level.dimension().location().toString();
                trackPortals(dimension, player);
                if (session.tracker().onPosition(dimension, player.getX(), player.getY(), player.getZ())) {
                    trackingDirty = true;
                }
                if (session.exploration().onPosition(dimension, player.getX(), player.getZ())) {
                    trackingDirty = true;
                }
                painter.tick(tiles, session.data().exploredOrEmpty(dimension), level, dimension,
                        player.getX(), player.getY(), player.getZ(), HomeBoundConfig.EXPLORE_RADIUS.get());

                updateRoute(dimension, player);
                routeLine.update(level, player, session);

                if (pendingRespawnCheck) {
                    pendingRespawnCheck = false;
                    session.checkHomeAfterRespawn(dimension, player.getX(), player.getZ());
                }
            }

            long now = System.currentTimeMillis();
            if ((trackingDirty || tiles.isDirty()) && now - lastTrackingSave >= TRACKING_SAVE_INTERVAL_MS) {
                saveNow(now);
            }
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound tick failed", e);
        }
    }

    /** FR-05 / FR-08: refresh the HUD guidance; announce a reroute or an arrival with a toast. */
    private void updateRoute(String dimension, LocalPlayer player) {
        Point here = new Point(player.getX(), player.getY(), player.getZ());
        RouteFollower active = session.activeRoute();
        if (active == null) {
            // A route saved before leaving the world comes back once the player is in the pin's dimension.
            session.resumeRoute(dimension, here).ifPresent(pin -> NoticeToast.show(
                    Component.translatable("toast.homebound.resumed"), Component.literal(pin.name()), PinLook.item(pin)));
            return;
        }
        Pin destination = session.findById(active.route().pinId()).orElse(null);
        switch (session.updateRoute(dimension, here)) {
            case REROUTED -> {
                long now = System.currentTimeMillis();
                if (now - lastRerouteToast >= REROUTE_TOAST_INTERVAL_MS) {
                    lastRerouteToast = now;
                    NoticeToast.show(Component.translatable("toast.homebound.rerouted"),
                            Component.translatable("toast.homebound.rerouted.detail"), new ItemStack(Items.COMPASS));
                }
            }
            case NEXT_LEG -> {
                if (destination != null) {
                    NoticeToast.show(Component.translatable("toast.homebound.next_leg"),
                            Component.literal(destination.name()), PinLook.item(destination));
                }
            }
            case ARRIVED -> {
                if (destination != null) {
                    NoticeToast.show(Component.translatable("toast.homebound.arrived"),
                            Component.literal(destination.name()), PinLook.item(destination));
                }
            }
            case NONE -> {
            }
        }
    }

    /** A settled position in a new dimension (not after a death) records the portal trip. */
    private void trackPortals(String dimension, LocalPlayer player) {
        int x = (int) Math.floor(player.getX());
        int y = (int) Math.floor(player.getY());
        int z = (int) Math.floor(player.getZ());
        if (lastDimension != null && !lastDimension.equals(dimension) && !diedSinceLastPosition
                && session.recordPortal(lastDimension, lastX, lastY, lastZ, dimension, x, y, z)) {
            HomeBound.LOGGER.info("HomeBound remembered a portal: {} {}, {}, {} -> {} {}, {}, {}",
                    lastDimension, lastX, lastY, lastZ, dimension, x, y, z);
        }
        lastDimension = dimension;
        lastX = x;
        lastY = y;
        lastZ = z;
        diedSinceLastPosition = false;
    }

    private boolean guidanceAllowedByConfig() {
        return GuidancePolicy.isAllowed(HomeBoundConfig.GUIDANCE_ENABLED.get(),
                HomeBoundConfig.GUIDANCE_DISABLED_WORLDS.get(), worldKey);
    }

    /** FR-12: follows config changes while playing; tells the player when guidance is turned off. */
    private void checkGuidanceSetting() {
        boolean allowed = guidanceAllowedByConfig();
        if (allowed == session.guidanceAllowed() && ticksSinceLogin != SETTLE_TICKS) {
            return;
        }
        if (allowed != session.guidanceAllowed()) {
            session.setGuidanceAllowed(allowed);
            HomeBound.LOGGER.info("HomeBound guidance turned {} by config", allowed ? "on" : "off");
        }
        if (!allowed) {
            // Shown once after joining a world where guidance is off, and whenever it gets turned off.
            NoticeToast.show(Component.translatable("toast.homebound.guidance_off"),
                    Component.translatable("toast.homebound.guidance_off.detail"), new ItemStack(Items.BARRIER));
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
            diedSinceLastPosition = true;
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
        if (tiles.isDirty()) {
            tileStore.saveAsync(tiles);
        }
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
        if (tiles != null && tileStore != null) {
            try {
                tileStore.saveSync(tiles);
            } catch (Exception e) {
                HomeBound.LOGGER.error("HomeBound failed to save the map on logout", e);
            }
        }
        if (store != null) {
            store.close();
        }
        if (tileStore != null) {
            tileStore.close();
        }
        mapTextures.clear();
        session = null;
        store = null;
        tileStore = null;
        tiles = null;
    }
}
