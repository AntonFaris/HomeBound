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
import java.util.Locale;
import java.util.Map;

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
        try {
            int version = root.has("version") ? root.get("version").getAsInt() : NavData.SCHEMA_VERSION;
            if (version > NavData.SCHEMA_VERSION) {
                throw new JsonParseException("nav_data.json is from a newer HomeBound (schema " + version + ")");
            }

            NavData data = new NavData();
            if (root.has("nextPinNumber")) {
                data.setNextPinNumber(root.get("nextPinNumber").getAsInt());
            }

            if (root.has("pins")) {
                for (JsonElement el : root.getAsJsonArray("pins")) {
                    data.pins().add(readPin(el.getAsJsonObject()));
                }
            }

            if (root.has("breadcrumbs")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("breadcrumbs").entrySet()) {
                    Deque<Breadcrumb> list = data.breadcrumbs(e.getKey());
                    for (JsonElement el : e.getValue().getAsJsonArray()) {
                        JsonArray a = el.getAsJsonArray();
                        list.addLast(new Breadcrumb(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(),
                                a.size() > 3 && a.get(3).getAsInt() != 0));
                    }
                }
            }
            return data;
        } catch (JsonParseException e) {
            throw e;
        } catch (RuntimeException e) {
            // ClassCastException, IllegalStateException, NPE, IllegalArgumentException from bad field values
            throw new JsonParseException("Invalid nav_data.json structure: " + e, e);
        }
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
