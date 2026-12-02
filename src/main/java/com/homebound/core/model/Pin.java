package com.homebound.core.model;

import java.util.Objects;
import java.util.UUID;

/** A saved location. Mutable so pins can be renamed, recolored or moved in place. */
public final class Pin {
    private final String id;
    private final PinType type;
    private final long createdAt;
    private String name;
    private String dimension;
    private int x;
    private int y;
    private int z;
    private int color;
    /** True when the backing bed / anchor appears to be gone (HOME_RESPAWN only). */
    private boolean stale;

    public Pin(String id, PinType type, String name, String dimension, int x, int y, int z, int color,
               long createdAt, boolean stale) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
        this.name = Objects.requireNonNull(name, "name");
        this.dimension = Objects.requireNonNull(dimension, "dimension");
        this.x = x;
        this.y = y;
        this.z = z;
        this.color = color;
        this.createdAt = createdAt;
        this.stale = stale;
    }

    public static Pin create(PinType type, String name, String dimension, int x, int y, int z, int color) {
        return new Pin(UUID.randomUUID().toString(), type, name, dimension, x, y, z, color,
                System.currentTimeMillis(), false);
    }

    public String id() { return id; }
    public PinType type() { return type; }
    public long createdAt() { return createdAt; }
    public String name() { return name; }
    public String dimension() { return dimension; }
    public int x() { return x; }
    public int y() { return y; }
    public int z() { return z; }
    public int color() { return color; }
    public boolean stale() { return stale; }

    public void setName(String name) { this.name = Objects.requireNonNull(name, "name"); }
    public void setColor(int color) { this.color = color; }
    public void setStale(boolean stale) { this.stale = stale; }

    public void moveTo(String dimension, int x, int y, int z) {
        this.dimension = Objects.requireNonNull(dimension, "dimension");
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public String toString() {
        return type + " '" + name + "' " + dimension + " [" + x + ", " + y + ", " + z + "]" + (stale ? " (stale)" : "");
    }
}
