package com.warcontry.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gestion serveur des IP de confiance.
 * Les adresses IP ne sont jamais écrites en clair : seules des empreintes HMAC
 * sont conservées dans config/warcontryauth/trusted-ips.json.
 *
 * Cette classe doit être appelée uniquement depuis le serveur.
 */
public final class WarContryAuthTrustManager {

    private static final int MAX_TRUSTED_IPS_PER_PLAYER = 5;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get()
            .resolve("warcontryauth")
            .resolve("trusted-ips.json");

    private static final Map<UUID, Set<String>> TRUSTED_IP_HASHES =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean loaded = false;

    private WarContryAuthTrustManager() {
    }

    private static synchronized void loadIfNeeded() {
        if (loaded) {
            return;
        }
        loaded = true;

        try {
            if (!Files.exists(FILE)) {
                return;
            }

            JsonObject root = JsonParser.parseString(
                    Files.readString(FILE, StandardCharsets.UTF_8)
            ).getAsJsonObject();

            for (String uuidText : root.keySet()) {
                try {
                    UUID playerUuid = UUID.fromString(uuidText);
                    Set<String> hashes = new HashSet<>();

                    root.getAsJsonArray(uuidText).forEach(element -> {
                        if (element.isJsonPrimitive()
                                && element.getAsJsonPrimitive().isString()) {
                            hashes.add(element.getAsString());
                        }
                    });

                    TRUSTED_IP_HASHES.put(playerUuid, hashes);
                } catch (IllegalArgumentException ignored) {
                    // Ignore invalid UUID entries.
                }
            }
        } catch (Exception exception) {
            System.err.println("[War Contry Auth] Impossible de lire les IP de confiance : "
                    + exception.getMessage());
        }
    }

    private static String hashIp(InetAddress address) {
        String secret = WarContryAuthConfig.MINECRAFT_LINK_SECRET.get();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException(
                    "Configure le secret serveur War Contry Auth (minimum 32 caractères)."
            );
        }

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            ));
            byte[] digest = mac.doFinal(
                    address.getHostAddress().getBytes(StandardCharsets.UTF_8)
            );

            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Erreur lors du hachage de l'IP.", exception);
        }
    }

    public static synchronized boolean isTrusted(UUID playerUuid, InetAddress address) {
        loadIfNeeded();
        if (address == null) {
            return false;
        }

        Set<String> hashes = TRUSTED_IP_HASHES.get(playerUuid);
        if (hashes == null) {
            return false;
        }

        return hashes.contains(hashIp(address));
    }

    /**
     * Ajoute une IP de confiance. Retourne false si la limite est atteinte
     * ou si l'adresse est déjà enregistrée.
     */
    public static synchronized boolean addTrustedIp(UUID playerUuid, InetAddress address) {
        loadIfNeeded();
        if (address == null) {
            return false;
        }

        Set<String> hashes = TRUSTED_IP_HASHES.computeIfAbsent(
                playerUuid, ignored -> new HashSet<>()
        );
        String hash = hashIp(address);

        if (hashes.contains(hash)) {
            return true;
        }
        if (hashes.size() >= MAX_TRUSTED_IPS_PER_PLAYER) {
            return false;
        }

        hashes.add(hash);
        save();
        return true;
    }

    public static synchronized boolean removeTrustedIp(UUID playerUuid, InetAddress address) {
        loadIfNeeded();
        if (address == null) {
            return false;
        }

        Set<String> hashes = TRUSTED_IP_HASHES.get(playerUuid);
        if (hashes == null || !hashes.remove(hashIp(address))) {
            return false;
        }

        if (hashes.isEmpty()) {
            TRUSTED_IP_HASHES.remove(playerUuid);
        }
        save();
        return true;
    }

    public static synchronized int getTrustedIpCount(UUID playerUuid) {
        loadIfNeeded();
        Set<String> hashes = TRUSTED_IP_HASHES.get(playerUuid);
        return hashes == null ? 0 : hashes.size();
    }

    private static synchronized void save() {
        JsonObject root = new JsonObject();
        TRUSTED_IP_HASHES.forEach((uuid, hashes) -> {
            var array = new com.google.gson.JsonArray();
            hashes.forEach(array::add);
            root.add(uuid.toString(), array);
        });

        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            System.err.println("[War Contry Auth] Impossible d'enregistrer les IP de confiance : "
                    + exception.getMessage());
        }
    }
}
