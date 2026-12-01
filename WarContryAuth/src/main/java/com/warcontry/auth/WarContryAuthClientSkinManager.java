package com.warcontry.auth;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Télécharge les PNG Supabase et les enregistre comme textures Minecraft locales. */
public final class WarContryAuthClientSkinManager {
    private static final ConcurrentMap<UUID, ResourceLocation> SKINS = new ConcurrentHashMap<>();
    private static final int MAX_SKIN_BYTES = 2 * 1024 * 1024;

    private WarContryAuthClientSkinManager() {}

    public static ResourceLocation getSkin(UUID playerId) {
        return SKINS.get(playerId);
    }

    public static void setSkin(UUID playerId, String skinUrl) {
        if (skinUrl == null || skinUrl.isBlank()) {
            Minecraft.getInstance().execute(() -> removeSkin(playerId));
            return;
        }

        CompletableFuture.runAsync(() -> downloadSkin(playerId, skinUrl))
                .exceptionally(error -> {
                    System.err.println("[War Contry Auth] Téléchargement du skin impossible pour "
                            + playerId + " : " + error.getMessage());
                    return null;
                });
    }

    private static void downloadSkin(UUID playerId, String skinUrl) {
        HttpURLConnection connection = null;
        NativeImage image = null;
        try {
            URI uri = URI.create(skinUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || !uri.getPath().contains("/storage/v1/object/public/minecraft-skins/")) {
                throw new IllegalArgumentException("URL de skin refusée.");
            }

            connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "image/png");
            connection.connect();

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("Supabase a répondu HTTP " + connection.getResponseCode());
            }
            long length = connection.getContentLengthLong();
            if (length > MAX_SKIN_BYTES) {
                throw new IllegalArgumentException("Le fichier du skin dépasse 2 Mo.");
            }

            try (InputStream input = connection.getInputStream()) {
                image = NativeImage.read(input);
            }
            if (image.getWidth() != 64 || image.getHeight() != 64) {
                throw new IllegalArgumentException("Le skin doit être une image PNG de 64 x 64 pixels.");
            }

            NativeImage readyImage = image;
            image = null;
            Minecraft.getInstance().execute(() -> {
                ResourceLocation location = new ResourceLocation(
                        "warcountryauth", "skins/" + playerId.toString().replace("-", "")
                );
                ResourceLocation previous = SKINS.put(playerId, location);
                if (previous != null) {
                    Minecraft.getInstance().getTextureManager().release(previous);
                }
                Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(readyImage));
                System.out.println("[War Contry Auth] Texture personnalisée chargée : " + playerId);
            });
        } catch (Exception exception) {
            if (image != null) image.close();
            throw new RuntimeException(exception);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void removeSkin(UUID playerId) {
        ResourceLocation previous = SKINS.remove(playerId);
        if (previous != null) {
            Minecraft.getInstance().getTextureManager().release(previous);
        }
    }
}
