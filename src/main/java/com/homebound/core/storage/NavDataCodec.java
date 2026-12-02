package com.homebound.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.NavData;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinType;

import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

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
        return GSON.toJson(root);
    }

    /** @throws JsonParseException if the text is not a valid nav_data.json */
    public static NavData fromJson(String json) {
        return fromJson(json, problem -> {
        });
    }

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

        JsonArray pins = arrayOrSkip(root, "pins", onSkipped);
        if (pins != null) {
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
        return data;
    }

    private static JsonArray arrayOrSkip(JsonObject root, String key, Consumer<String> onSkipped) {
        JsonElement el = root.get(key);
        if (el == null) {
            return null;
        }
        if (!el.isJsonArray()) {
            onSkipped.accept(key + " (not a list)");
            return null;
        }
        return el.getAsJsonArray();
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
