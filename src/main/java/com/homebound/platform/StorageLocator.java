package com.homebound.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Decides where nav_data.json lives (FR-11). Everything stays on the player's machine (NFR-02).
 * <ul>
 *   <li>Singleplayer / LAN host: {@code saves/<world>/homebound/nav_data.json}</li>
 *   <li>Multiplayer: {@code <gameDir>/homebound/servers/<server address>/nav_data.json}</li>
 * </ul>
 */
final class StorageLocator {
    static final String FILE_NAME = "nav_data.json";

    private StorageLocator() {
    }

    static Path resolve(Minecraft mc) {
        IntegratedServer singleplayer = mc.getSingleplayerServer();
        if (singleplayer != null) {
            return singleplayer.getWorldPath(LevelResource.ROOT).resolve("homebound").resolve(FILE_NAME).normalize();
        }
        ServerData server = mc.getCurrentServer();
        String folder = server != null && server.ip != null && !server.ip.isBlank() ? sanitize(server.ip) : "unknown";
        return mc.gameDirectory.toPath().resolve("homebound").resolve("servers").resolve(folder).resolve(FILE_NAME);
    }

    /** Turns a server address like "Play.Example.com:25565" into a safe folder name: "play.example.com_25565". */
    static String sanitize(String address) {
        String cleaned = address.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        cleaned = cleaned.replaceAll("^\\.+", "_");
        return cleaned.isEmpty() ? "unknown" : cleaned;
    }
}
