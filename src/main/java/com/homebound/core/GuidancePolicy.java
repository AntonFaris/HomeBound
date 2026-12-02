package com.homebound.core;

import java.util.List;
import java.util.Locale;

/**
 * FR-12: decides whether route guidance is allowed in the current world, from the player's client config:
 * a global switch plus a list of worlds / servers where guidance is turned off.
 */
public final class GuidancePolicy {
    private GuidancePolicy() {
    }

    /**
     * @param enabled    the global switch ({@code guidance.enabled})
     * @param disabledIn world folder names or server addresses ({@code guidance.disabledWorlds}); compared
     *                   ignoring case and surrounding spaces
     * @param worldKey   the current world's folder name (singleplayer / LAN host) or server address
     */
    public static boolean isAllowed(boolean enabled, List<? extends String> disabledIn, String worldKey) {
        if (!enabled) {
            return false;
        }
        String key = normalize(worldKey);
        return disabledIn.stream().noneMatch(entry -> entry != null && normalize(entry).equals(key));
    }

    private static String normalize(String s) {
        return s == null ? "" : s.strip().toLowerCase(Locale.ROOT);
    }
}
