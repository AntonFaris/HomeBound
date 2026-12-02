package com.homebound.core;

import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.model.PinType;
import com.homebound.core.tracking.BreadcrumbTracker;
import com.homebound.core.tracking.ExplorationTracker;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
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

    private final NavData data;
    private final BreadcrumbTracker tracker;
    private final ExplorationTracker exploration;
    private final Runnable onPinsChanged;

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
            onPinsChanged.run();
        }
        return removed;
    }
}
