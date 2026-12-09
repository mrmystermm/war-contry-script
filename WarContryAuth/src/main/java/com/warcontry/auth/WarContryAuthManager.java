package com.warcontry.auth;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

public class WarContryAuthManager {

    private static final Set<UUID> AUTHENTICATED_PLAYERS =
            ConcurrentHashMap.newKeySet();

    private static final ConcurrentHashMap<UUID, String> WARCONTRY_USERNAMES =
            new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<UUID, String> PENDING_2FA =
            new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<UUID, BadgeInfo> BADGES = new ConcurrentHashMap<>();

    private static final ResourceLocation BADGE_FONT =
            new ResourceLocation(WarContryAuth.MOD_ID, "badges");

    private static final ResourceLocation DEFAULT_FONT =
            new ResourceLocation("minecraft", "default");

    public record BadgeInfo(String id, String name, int color) {}

    private WarContryAuthManager() {
    }

    public static void authenticate(UUID playerUuid) {
        PENDING_2FA.remove(playerUuid);
        AUTHENTICATED_PLAYERS.add(playerUuid);
    }

    public static void setWarContryUsername(UUID playerUuid, String username) {
        if (username == null || username.isBlank()) return;
        WARCONTRY_USERNAMES.put(playerUuid, username.trim());
    }

    public static String getWarContryUsername(UUID playerUuid) {
        return WARCONTRY_USERNAMES.get(playerUuid);
    }

    public static void setBadge(UUID playerUuid, String id, String name, int color) {
        if (id == null || id.isBlank() || "none".equals(id)) BADGES.remove(playerUuid);
        else BADGES.put(playerUuid, new BadgeInfo(id, name, color));
    }

    public static BadgeInfo getBadge(UUID playerUuid) {
        return BADGES.get(playerUuid);
    }

    private static int getBadgeGlyph(String badgeId) {
        return switch (badgeId) {
            case "owner" -> 0xE000;
            case "responsable_staff" -> 0xE001;
            case "administrateur" -> 0xE002;
            case "moderateur" -> 0xE003;
            case "super_moderateur" -> 0xE004;
            case "helper" -> 0xE005;
            case "s1" -> 0xE006;
            case "og" -> 0xE007;
            case "riche" -> 0xE008;
            default -> -1;
        };
    }

    public static Component formatPlayerName(UUID playerUuid, String username) {
        BadgeInfo badge = BADGES.get(playerUuid);

        // Match every player name to the selected badge color, including Owner.
        int usernameColor = badge == null ? 0xFFFFFF : badge.color();

        // Explicitly restore Minecraft's default font for the username.
        // Without this, the custom badge font can be inherited by appended text,
        // causing every character in the player's name to render as a missing glyph.
        MutableComponent name = Component.literal(username)
                .setStyle(Style.EMPTY.withColor(usernameColor).withFont(DEFAULT_FONT));

        if (badge == null) return name;

        int glyph = getBadgeGlyph(badge.id());
        if (glyph < 0) return name;

        String glyphCharacter = new String(Character.toChars(glyph));
        MutableComponent plaque = Component.literal(glyphCharacter)
                .setStyle(Style.EMPTY.withFont(BADGE_FONT));

        MutableComponent separator = Component.literal(" ")
                .setStyle(Style.EMPTY.withFont(DEFAULT_FONT));

        return plaque.append(separator).append(name);
    }

    public static boolean isAuthenticated(UUID playerUuid) {
        return AUTHENTICATED_PLAYERS.contains(playerUuid);
    }

    public static void unauthenticate(UUID playerUuid) {
        AUTHENTICATED_PLAYERS.remove(playerUuid);
        PENDING_2FA.remove(playerUuid);
    }

    public static void setPending2FA(UUID playerUuid, String challengeId) {
        if (challengeId == null || challengeId.isBlank()) {
            throw new IllegalArgumentException("Identifiant 2FA invalide.");
        }
        PENDING_2FA.put(playerUuid, challengeId);
    }

    public static String getPending2FA(UUID playerUuid) {
        return PENDING_2FA.get(playerUuid);
    }

    public static void clearPending2FA(UUID playerUuid) {
        PENDING_2FA.remove(playerUuid);
    }

    public static void removeWarContryUsername(UUID playerUuid) {
        WARCONTRY_USERNAMES.remove(playerUuid);
        BADGES.remove(playerUuid);
    }
}
