package com.warcontry.auth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Cache local des badges reçus du serveur Minecraft. */
public final class WarContryAuthClientBadgeManager {
    public record Badge(String label, int color) {}
    private static final Map<UUID, Badge> BADGES = new ConcurrentHashMap<>();

    private WarContryAuthClientBadgeManager() {}

    public static void setBadge(UUID playerId, String label, int color) {
        if (label == null || label.isBlank()) {
            BADGES.remove(playerId);
        } else {
            BADGES.put(playerId, new Badge(label, color));
        }
    }

    public static Badge getBadge(UUID playerId) {
        return BADGES.get(playerId);
    }
}
