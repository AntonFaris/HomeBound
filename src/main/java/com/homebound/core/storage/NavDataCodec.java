package com.homebound.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinType;
import com.homebound.core.model.PortalLink;

import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Converts {@link NavData} to and from the nav_data.json format (schema v1).
 * Written by hand rather than via reflection so the file format stays stable
 * when the Java classes change.
 */
public final class NavDataCodec {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private NavDataCodec() {
    }

    public static String toJson(NavData data) {
        JsonObject root = new JsonObject();
        root.addProperty("version", NavData.SCHEMA_VERSION);
        root.addProperty("nextPinNumber", data.nextPinNumber());
        if (data.activeRoutePinId() != null) {
            root.addProperty("activeRoute", data.activeRoutePinId());
        }

        JsonArray pins = new JsonArray();
        for (Pin pin : data.pins()) {
            JsonObject p = new JsonObject();
            p.addProperty("id", pin.id());
            p.addProperty("type", pin.type().name());
            p.addProperty("name", pin.name());
            p.addProperty("dimension", pin.dimension());
            p.addProperty("x", pin.x());
            p.addProperty("y", pin.y());
            p.addProperty("z", pin.z());
            p.addProperty("color", String.format(Locale.ROOT, "#%08X", pin.color()));
            p.addProperty("createdAt", pin.createdAt());
            p.addProperty("stale", pin.stale());
            pins.add(p);
        }
        root.add("pins", pins);

        JsonObject crumbs = new JsonObject();
        for (Map.Entry<String, Deque<Breadcrumb>> e : data.breadcrumbs().entrySet()) {
            JsonArray list = new JsonArray();
            for (Breadcrumb b : e.getValue()) {
                JsonArray point = new JsonArray(4);
                point.add(b.x());
                point.add(b.y());
                point.add(b.z());
                point.add(b.segmentStart() ? 1 : 0);
                list.add(point);
            }
            crumbs.add(e.getKey(), list);
        }
        root.add("breadcrumbs", crumbs);

        JsonObject explored = new JsonObject();
        for (Map.Entry<String, Set<Long>> e : data.explored().entrySet()) {
            JsonArray list = new JsonArray();
            Map<Long, Integer> colors = data.chunkColorsOrEmpty(e.getKey());
            for (long key : e.getValue()) {
                JsonArray chunk = new JsonArray(3);
                chunk.add(ChunkKey.x(key));
                chunk.add(ChunkKey.z(key));
                Integer color = colors.get(key);
                if (color != null) {
                    chunk.add(color & 0xFFFFFF); // optional third number: terrain color as RGB
                }
                list.add(chunk);
            }
            explored.add(e.getKey(), list);
        }
        root.add("explored", explored);

        JsonArray portals = new JsonArray();
        for (PortalLink link : data.portals()) {
            JsonObject p = new JsonObject();
            p.addProperty("from", link.fromDimension());
            p.addProperty("fx", link.fromX());
            p.addProperty("fy", link.fromY());
            p.addProperty("fz", link.fromZ());
            p.addProperty("to", link.toDimension());
            p.addProperty("tx", link.toX());
            p.addProperty("ty", link.toY());
            p.addProperty("tz", link.toZ());
            portals.add(p);
        }
        root.add("portals", portals);
        return compactNumberLists(GSON.toJson(root));
    }

    /** Pretty printing puts every number on its own line; put short number lists like [x, y, z, 1] on one line. */
    private static String compactNumberLists(String json) {
        return NUMBER_LIST.matcher(json).replaceAll(m ->
                "[" + LIST_SEPARATOR.matcher(m.group(1)).replaceAll(", ") + "]");
    }

    /**
     * A pretty-printed list of integers. It must start with a line break, which a pin name can never
     * contain (it would be escaped), so text like "Base [1,2]" inside a name is never touched.
     */
    private static final Pattern NUMBER_LIST = Pattern.compile("\\[[ \\t]*\\R\\s*(-?\\d+(?:\\s*,\\s*-?\\d+)*)\\s*]");
    private static final Pattern LIST_SEPARATOR = Pattern.compile("\\s*,\\s*");

    /**
     * Parses nav_data.json. A broken pin or breadcrumb is skipped (and reported to {@code onSkipped})
     * instead of failing the whole file, so one bad entry can't wipe out every other pin.
     *
     * @throws JsonParseException only if the file as a whole is unusable (not JSON, not an object,
     *                            or written by a newer schema)
     */
    public static NavData fromJson(String json, Consumer<String> onSkipped) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            throw new JsonParseException("Malformed JSON", e);
        }
        if (parsed == null || !parsed.isJsonObject()) {
            throw new JsonParseException("Root is not an object");
        }
        JsonObject root = parsed.getAsJsonObject();

        int version;
        try {
            version = root.has("version") ? root.get("version").getAsInt() : NavData.SCHEMA_VERSION;
        } catch (RuntimeException e) {
            throw new JsonParseException("Invalid \"version\": " + e, e);
        }
        if (version > NavData.SCHEMA_VERSION) {
            throw new JsonParseException("nav_data.json is from a newer HomeBound (schema " + version + ")");
        }

        NavData data = new NavData();
        try {
            if (root.has("nextPinNumber")) {
                data.setNextPinNumber(root.get("nextPinNumber").getAsInt());
            }
        } catch (RuntimeException e) {
            onSkipped.accept("nextPinNumber (" + e + ")");
        }
        try {
            if (root.has("activeRoute")) {
                data.setActiveRoutePinId(root.get("activeRoute").getAsString());
            }
        } catch (RuntimeException e) {
            onSkipped.accept("activeRoute (" + e + ")");
        }

        JsonElement pinsElement = root.get("pins");
        if (pinsElement != null && !pinsElement.isJsonArray()) {
            onSkipped.accept("pins (not a list)");
        } else if (pinsElement != null) {
            JsonArray pins = pinsElement.getAsJsonArray();
            Set<String> seenIds = new HashSet<>();
            boolean seenOrigin = false;
            boolean seenHome = false;
            for (int i = 0; i < pins.size(); i++) {
                Pin pin;
                try {
                    pin = readPin(pins.get(i).getAsJsonObject());
                } catch (RuntimeException e) {
                    onSkipped.accept("pins[" + i + "] (" + e + ")");
                    continue;
                }
                boolean duplicate = !seenIds.add(pin.id())
                        || (pin.type() == PinType.WORLD_ORIGIN && seenOrigin)
                        || (pin.type() == PinType.HOME_RESPAWN && seenHome);
                if (duplicate) {
                    onSkipped.accept("pins[" + i + "] (duplicate " + pin.type() + " / id " + pin.id() + ")");
                    continue;
                }
                seenOrigin |= pin.type() == PinType.WORLD_ORIGIN;
                seenHome |= pin.type() == PinType.HOME_RESPAWN;
                data.pins().add(pin);
            }
        }

        JsonElement crumbs = root.get("breadcrumbs");
        if (crumbs != null && !crumbs.isJsonObject()) {
            onSkipped.accept("breadcrumbs (not an object)");
        } else if (crumbs != null) {
            for (Map.Entry<String, JsonElement> e : crumbs.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonArray()) {
                    onSkipped.accept("breadcrumbs." + e.getKey() + " (not a list)");
                    continue;
                }
                JsonArray points = e.getValue().getAsJsonArray();
                Deque<Breadcrumb> list = data.breadcrumbs(e.getKey());
                for (int i = 0; i < points.size(); i++) {
                    try {
                        JsonArray a = points.get(i).getAsJsonArray();
                        list.addLast(new Breadcrumb(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(),
                                a.size() > 3 && a.get(3).getAsInt() != 0));
                    } catch (RuntimeException ex) {
                        onSkipped.accept("breadcrumbs." + e.getKey() + "[" + i + "] (" + ex + ")");
                    }
                }
            }
        }

        JsonElement explored = root.get("explored");
        if (explored != null && !explored.isJsonObject()) {
            onSkipped.accept("explored (not an object)");
        } else if (explored != null) {
            for (Map.Entry<String, JsonElement> e : explored.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonArray()) {
                    onSkipped.accept("explored." + e.getKey() + " (not a list)");
                    continue;
                }
                JsonArray chunks = e.getValue().getAsJsonArray();
                Set<Long> set = data.explored(e.getKey());
                for (int i = 0; i < chunks.size(); i++) {
                    try {
                        JsonArray a = chunks.get(i).getAsJsonArray();
                        long key = ChunkKey.pack(a.get(0).getAsInt(), a.get(1).getAsInt());
                        set.add(key);
                        if (a.size() >= 3) {
                            data.chunkColors(e.getKey()).put(key, a.get(2).getAsInt() & 0xFFFFFF);
                        }
                    } catch (RuntimeException ex) {
                        onSkipped.accept("explored." + e.getKey() + "[" + i + "] (" + ex + ")");
                    }
                }
            }
        }

        JsonElement portals = root.get("portals");
        if (portals != null && !portals.isJsonArray()) {
            onSkipped.accept("portals (not a list)");
        } else if (portals != null) {
            JsonArray list = portals.getAsJsonArray();
            for (int i = 0; i < list.size(); i++) {
                try {
                    JsonObject p = list.get(i).getAsJsonObject();
                    data.portals().add(new PortalLink(
                            p.get("from").getAsString(), p.get("fx").getAsInt(), p.get("fy").getAsInt(), p.get("fz").getAsInt(),
                            p.get("to").getAsString(), p.get("tx").getAsInt(), p.get("ty").getAsInt(), p.get("tz").getAsInt()));
                } catch (RuntimeException ex) {
                    onSkipped.accept("portals[" + i + "] (" + ex + ")");
                }
            }
        }
        return data;
    }

    private static Pin readPin(JsonObject p) {
        return new Pin(
                p.get("id").getAsString(),
                PinType.valueOf(p.get("type").getAsString()),
                p.get("name").getAsString(),
                p.get("dimension").getAsString(),
                p.get("x").getAsInt(),
                p.get("y").getAsInt(),
                p.get("z").getAsInt(),
                parseColor(p.get("color").getAsString()),
                p.has("createdAt") ? p.get("createdAt").getAsLong() : 0L,
                p.has("stale") && p.get("stale").getAsBoolean());
    }

    private static int parseColor(String s) {
        String hex = s.startsWith("#") ? s.substring(1) : s;
        return (int) Long.parseLong(hex, 16);
    }
}
