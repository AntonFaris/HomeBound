package com.homebound.core.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything HomeBound stores for one world / server. Serialized to nav_data.json. */
public final class NavData {
    public static final int SCHEMA_VERSION = 1;

    private final List<Pin> pins = new ArrayList<>();
    /** Dimension id -> checkpoints, oldest first. */
    private final Map<String, Deque<Breadcrumb>> breadcrumbs = new LinkedHashMap<>();
    /** Next number for the "Saved Pin N" default name. */
    private int nextPinNumber = 1;

    public List<Pin> pins() {
        return pins;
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
}
