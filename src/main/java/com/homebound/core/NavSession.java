package com.homebound.core;

import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.model.PinType;
import com.homebound.core.route.Guidance;
import com.homebound.core.route.Point;
import com.homebound.core.route.Route;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.route.TrailRouter;
import com.homebound.core.tracking.BreadcrumbTracker;
import com.homebound.core.tracking.ExplorationTracker;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntSupplier;

/**
 * The navigation state of the world / server the player is currently in, plus every
 * operation that changes pins. Pure Java: the platform layer feeds it events and
 * {@code onPinsChanged} persists the data (FR-11: every pin change is saved immediately).
 */
public final class NavSession {
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String WORLD_ORIGIN_NAME = "World Origin";
    public static final String HOME_RESPAWN_NAME = "Home / Respawn";
    /** Respawning further than this from the Home pin means the bed / anchor no longer works. */
    public static final double HOME_RESPAWN_RADIUS = 16.0;
    /** FR-08: within this many blocks (horizontal) of the destination the route ends as "arrived". */
    public static final double ARRIVAL_RADIUS = 3.0;
    /** FR-08: arriving also needs the player within this many blocks above or below the pin (caves, towers). */
    public static final double ARRIVAL_HEIGHT = 4.0;
    /** FR-08: further than this from the route, a new route is planned from where the player is. */
    public static final double OFF_ROUTE_DISTANCE = 10.0;

    /** What happened in one {@link #updateRoute} call. */
    public enum RouteUpdate { NONE, REROUTED, ARRIVED }

    private final NavData data;
    private final BreadcrumbTracker tracker;
    private final ExplorationTracker exploration;
    private final Runnable onPinsChanged;
    private RouteFollower activeRoute;
    private boolean guidanceAllowed = true;

    public NavSession(NavData data, IntSupplier breadcrumbSpacing, IntSupplier breadcrumbCap,
                      IntSupplier exploreRadius, Runnable onPinsChanged) {
        this.data = data;
        this.tracker = new BreadcrumbTracker(data, breadcrumbSpacing, breadcrumbCap);
        this.exploration = new ExplorationTracker(data, exploreRadius);
        this.onPinsChanged = onPinsChanged;
    }

    public NavData data() {
        return data;
    }

    public BreadcrumbTracker tracker() {
        return tracker;
    }

    public ExplorationTracker exploration() {
        return exploration;
    }

    public List<Pin> pins() {
        return Collections.unmodifiableList(data.pins());
    }

    /** Pins in one dimension, in saved order (World Origin and Home / Respawn come first). */
    public List<Pin> pinsIn(String dimension) {
        return data.pins().stream().filter(p -> p.dimension().equals(dimension)).toList();
    }

    /** Pins in one dimension whose name contains {@code query} (case-insensitive). Blank matches all. */
    public List<Pin> searchPins(String dimension, String query) {
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return data.pins().stream()
                .filter(p -> p.dimension().equals(dimension))
                .filter(p -> q.isEmpty() || p.name().toLowerCase(Locale.ROOT).contains(q))
                .toList();
    }

    /** The color a new custom pin starts with: cycles through the swatches. */
    public int suggestedColor() {
        return PinColors.SWATCHES.get((data.nextPinNumber() - 1) % PinColors.SWATCHES.size());
    }

    /** The name a new custom pin gets if the player leaves it blank. */
    public String suggestedName() {
        return "Saved Pin " + data.nextPinNumber();
    }

    public Optional<Pin> find(PinType type) {
        return data.pins().stream().filter(p -> p.type() == type).findFirst();
    }

    public Optional<Pin> findById(String id) {
        return data.pins().stream().filter(p -> p.id().equals(id)).findFirst();
    }

    // ---- routes (FR-04, FR-05, FR-10). Not saved: a route ends when the player leaves the world. ----

    /**
     * Plans a route from {@code start} to a pin along the player's breadcrumbs, with straight-line
     * legs where the trail doesn't help (straight line only if there's no trail at all). Returns
     * empty if the pin doesn't exist or is in another dimension.
     */
    public Optional<Route> planRoute(String pinId, String dimension, Point start) {
        if (!guidanceAllowed) {
            return Optional.empty();
        }
        return findById(pinId)
                .filter(pin -> pin.dimension().equals(dimension))
                .map(pin -> TrailRouter.plan(pin.id(), dimension, data.breadcrumbsOrEmpty(dimension), start,
                        new Point(pin.x() + 0.5, pin.y(), pin.z() + 0.5)));
    }

    /**
     * Makes {@code route} the active route, replacing any previous one, and saves its destination so the
     * route comes back after rejoining. Returns null (and starts nothing) while guidance is turned off (FR-12).
     */
    public RouteFollower startRoute(Route route) {
        if (!guidanceAllowed) {
            return null;
        }
        activeRoute = new RouteFollower(route);
        rememberDestination(route.pinId());
        return activeRoute;
    }

    /**
     * After rejoining: plans a new route from the player to the saved destination and starts it. Waits
     * (returns empty) while the player is in another dimension than the pin or guidance is off. Forgets the
     * saved destination if the pin no longer exists.
     *
     * @return the resumed route's destination pin, if a route was started
     */
    public Optional<Pin> resumeRoute(String dimension, Point player) {
        String pinId = data.activeRoutePinId();
        if (pinId == null || activeRoute != null || !guidanceAllowed) {
            return Optional.empty();
        }
        Optional<Pin> pin = findById(pinId);
        if (pin.isEmpty()) {
            rememberDestination(null);
            return Optional.empty();
        }
        Optional<Route> route = planRoute(pinId, dimension, player);
        if (route.isEmpty()) {
            return Optional.empty(); // other dimension: try again once the player is back
        }
        activeRoute = new RouteFollower(route.get());
        activeRoute.update(player.x(), player.z());
        return pin;
    }

    /**
     * Called every tick with the player's position (FR-05, FR-08). Refreshes the HUD guidance, ends the
     * route when the player is within {@link #ARRIVAL_RADIUS} of the destination, and plans a new route
     * from the player's position when they are more than {@link #OFF_ROUTE_DISTANCE} off the route.
     * Does nothing outside the route's dimension.
     */
    public RouteUpdate updateRoute(String dimension, Point player) {
        if (activeRoute == null || !activeRoute.route().dimension().equals(dimension)) {
            return RouteUpdate.NONE;
        }
        Route route = activeRoute.route();
        if (findById(route.pinId()).isEmpty()) {
            cancelRoute();
            return RouteUpdate.NONE;
        }
        if (player.distanceTo(route.end()) <= ARRIVAL_RADIUS && Math.abs(player.y() - route.end().y()) <= ARRIVAL_HEIGHT) {
            cancelRoute();
            return RouteUpdate.ARRIVED;
        }
        Guidance guidance = activeRoute.update(player.x(), player.z());
        if (guidance.offRoute() > OFF_ROUTE_DISTANCE) {
            Optional<Route> fresh = planRoute(route.pinId(), dimension, player);
            if (fresh.isPresent()) {
                activeRoute = new RouteFollower(fresh.get());
                activeRoute.update(player.x(), player.z());
                return RouteUpdate.REROUTED;
            }
        }
        return RouteUpdate.NONE;
    }

    /** FR-12: whether routes and the HUD are allowed in this world (from the player's config). */
    public boolean guidanceAllowed() {
        return guidanceAllowed;
    }

    /** FR-12: turning guidance off also ends the active route. Returns true if a route was ended. */
    public boolean setGuidanceAllowed(boolean allowed) {
        guidanceAllowed = allowed;
        return !allowed && cancelRoute();
    }

    /** FR-10: stops guidance. Returns true if a route was active. */
    public boolean cancelRoute() {
        boolean wasActive = activeRoute != null;
        activeRoute = null;
        rememberDestination(null);
        return wasActive;
    }

    /** Saves (immediately, like a pin change) which pin the route goes to; null = no route. */
    private void rememberDestination(String pinId) {
        if (!Objects.equals(data.activeRoutePinId(), pinId)) {
            data.setActiveRoutePinId(pinId);
            onPinsChanged.run();
        }
    }

    /** The active route, or null when not navigating. */
    public RouteFollower activeRoute() {
        return activeRoute;
    }

    /** FR-02: creates the permanent World Origin pin the first time; never moves it afterwards. */
    public boolean ensureWorldOrigin(int x, int y, int z) {
        if (find(PinType.WORLD_ORIGIN).isPresent()) {
            return false;
        }
        data.pins().add(0, Pin.create(PinType.WORLD_ORIGIN, WORLD_ORIGIN_NAME, OVERWORLD, x, y, z, PinColors.WORLD_ORIGIN));
        onPinsChanged.run();
        return true;
    }

    /** FR-02: creates or moves the Home / Respawn pin to a newly set bed or anchor. */
    public Pin upsertHome(String dimension, int x, int y, int z) {
        Optional<Pin> existing = find(PinType.HOME_RESPAWN);
        Pin home;
        if (existing.isPresent()) {
            home = existing.get();
            home.moveTo(dimension, x, y, z);
            home.setStale(false);
        } else {
            home = Pin.create(PinType.HOME_RESPAWN, HOME_RESPAWN_NAME, dimension, x, y, z, PinColors.HOME_RESPAWN);
            int index = find(PinType.WORLD_ORIGIN).isPresent() ? 1 : 0;
            data.pins().add(index, home);
        }
        onPinsChanged.run();
        return home;
    }

    /**
     * Called after the player respawns from death. Respawning away from the Home pin means
     * the bed / anchor was broken or blocked, so the pin is marked stale (it is kept, not deleted).
     *
     * @return true if the stale flag changed
     */
    public boolean checkHomeAfterRespawn(String dimension, double x, double z) {
        Optional<Pin> home = find(PinType.HOME_RESPAWN);
        if (home.isEmpty()) {
            return false;
        }
        Pin pin = home.get();
        double dx = pin.x() + 0.5 - x;
        double dz = pin.z() + 0.5 - z;
        boolean atHome = pin.dimension().equals(dimension)
                && dx * dx + dz * dz <= HOME_RESPAWN_RADIUS * HOME_RESPAWN_RADIUS;
        if (pin.stale() == !atHome) {
            return false;
        }
        pin.setStale(!atHome);
        onPinsChanged.run();
        return true;
    }

    /** FR-03: adds a custom pin; a blank name becomes "Saved Pin N". */
    public Pin addCustomPin(String name, String dimension, int x, int y, int z, int color) {
        String finalName = name == null || name.isBlank() ? suggestedName() : name.strip();
        data.setNextPinNumber(data.nextPinNumber() + 1);
        Pin pin = Pin.create(PinType.CUSTOM, finalName, dimension, x, y, z, color);
        data.pins().add(pin);
        onPinsChanged.run();
        return pin;
    }

    /** FR-09: renames a custom pin. Returns false for locked or unknown pins, or a blank name. */
    public boolean renamePin(String id, String newName) {
        if (newName == null || newName.isBlank()) {
            return false;
        }
        Optional<Pin> pin = findById(id).filter(p -> !p.type().isLocked());
        pin.ifPresent(p -> {
            p.setName(newName.strip());
            onPinsChanged.run();
        });
        return pin.isPresent();
    }

    /** FR-09: recolors any pin (locked pins may be recolored, just not renamed or deleted). */
    public boolean recolorPin(String id, int color) {
        Optional<Pin> pin = findById(id);
        pin.ifPresent(p -> {
            p.setColor(color);
            onPinsChanged.run();
        });
        return pin.isPresent();
    }

    /** FR-09: deletes a custom pin. World Origin and Home / Respawn can't be deleted. */
    public boolean removePin(String id) {
        boolean removed = data.pins().removeIf(p -> p.id().equals(id) && !p.type().isLocked());
        if (removed) {
            if (id.equals(data.activeRoutePinId())) {
                activeRoute = null; // the destination is gone
                data.setActiveRoutePinId(null);
            }
            onPinsChanged.run();
        }
        return removed;
    }
}
