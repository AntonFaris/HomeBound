package com.homebound.core.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Everything HomeBound stores for one world / server. Serialized to nav_data.json. */
public final class NavData {
    public static final int SCHEMA_VERSION = 1;

    private final List<Pin> pins = new ArrayList<>();
    /** Portal trips the player made, newest last (fix #11). */
    private final List<PortalLink> portals = new ArrayList<>();
    /** Dimension id -> checkpoints, oldest first. */
    private final Map<String, Deque<Breadcrumb>> breadcrumbs = new LinkedHashMap<>();
    /** Dimension id -> explored chunks, packed with {@link ChunkKey}. */
    private final Map<String, Set<Long>> explored = new LinkedHashMap<>();
    /** Dimension id -> sampled terrain color (RGB) of explored chunks. Chunks without one draw as plain explored. */
    private final Map<String, Map<Long, Integer>> chunkColors = new LinkedHashMap<>();
    /** Next number for the "Saved Pin N" default name. */
    private int nextPinNumber = 1;
    /** The pin the player is being routed to, so the route comes back after rejoining; null if none. */
    private String activeRoutePinId;

    public List<Pin> pins() {
        return pins;
    }

    public List<PortalLink> portals() {
        return portals;
    }

    /** Read-only lookup that doesn't create an entry for an unvisited dimension. */
    public Collection<Breadcrumb> breadcrumbsOrEmpty(String dimension) {
        Deque<Breadcrumb> trail = breadcrumbs.get(dimension);
        return trail == null ? List.of() : trail;
    }

    public Map<String, Set<Long>> explored() {
        return explored;
    }

    /** The explored chunks of a dimension, created on first use. */
    public Set<Long> explored(String dimension) {
        return explored.computeIfAbsent(dimension, d -> new HashSet<>());
    }

    /** Read-only lookup that doesn't create an entry for an unvisited dimension. */
    public Set<Long> exploredOrEmpty(String dimension) {
        return explored.getOrDefault(dimension, Set.of());
    }

    /** Terrain colors of a dimension's chunks, created on first use. */
    public Map<Long, Integer> chunkColors(String dimension) {
        return chunkColors.computeIfAbsent(dimension, d -> new HashMap<>());
    }

    /** Read-only lookup that doesn't create an entry for an unvisited dimension. */
    public Map<Long, Integer> chunkColorsOrEmpty(String dimension) {
        return chunkColors.getOrDefault(dimension, Map.of());
    }

    public boolean isExplored(String dimension, int chunkX, int chunkZ) {
        return exploredOrEmpty(dimension).contains(ChunkKey.pack(chunkX, chunkZ));
    }

    public Map<String, Deque<Breadcrumb>> breadcrumbs() {
        return breadcrumbs;
    }

    public Deque<Breadcrumb> breadcrumbs(String dimension) {
        return breadcrumbs.computeIfAbsent(dimension, d -> new ArrayDeque<>());
    }

    public int nextPinNumber() {
        return nextPinNumber;
    }

    public void setNextPinNumber(int nextPinNumber) {
        this.nextPinNumber = Math.max(1, nextPinNumber);
    }

    public String activeRoutePinId() {
        return activeRoutePinId;
    }

    public void setActiveRoutePinId(String pinId) {
        this.activeRoutePinId = pinId;
    }
}
