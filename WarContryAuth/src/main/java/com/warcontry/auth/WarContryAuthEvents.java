package com.warcontry.auth;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = WarContryAuth.MOD_ID)
public class WarContryAuthEvents {

    private static final Map<UUID, String> SKIN_CACHE = new ConcurrentHashMap<>();

    private static void setWarContryUsername(ServerPlayer player, com.google.gson.JsonObject response) {
        if (response == null || !response.has("account") || !response.get("account").isJsonObject()) return;
        var account = response.getAsJsonObject("account");
        if (!account.has("username") || account.get("username").isJsonNull()) return;
        WarContryAuthManager.setWarContryUsername(player.getUUID(), account.get("username").getAsString());
        player.refreshDisplayName();
        player.refreshTabListName();
        loadMinecraftSkin(player);
        loadMinecraftBadges(player);
    }

    private static void loadMinecraftBadges(ServerPlayer player) {
        UUID playerId = player.getUUID();
        CompletableFuture.supplyAsync(() -> {
            try {
                return WarContryAuthAPI.getMinecraftBadges(playerId);
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        }).thenAccept(result -> player.server.execute(() -> {
            if (player.isRemoved() || !result.has("ok") || !result.get("ok").getAsBoolean()) return;
            try {
                if (result.has("selected") && result.get("selected").isJsonObject()) {
                    JsonObject badge = result.getAsJsonObject("selected");
                    String id = badge.get("id").getAsString();
                    String name = badge.get("name").getAsString();
                    String hex = badge.get("color").getAsString().replace("#", "");
                    int color = Integer.parseInt(hex, 16);
                    WarContryAuthManager.setBadge(playerId, id, name, color);
                } else {
                    WarContryAuthManager.setBadge(playerId, "none", "", 0xFFFFFF);
                }
                player.refreshDisplayName();
                player.refreshTabListName();
                System.out.println("[War Contry Auth] Badge synchronisé pour " + player.getGameProfile().getName());
            } catch (Exception exception) {
                System.err.println("[War Contry Auth] Données de badge invalides : " + exception.getMessage());
            }
        })).exceptionally(error -> {
            System.err.println("[War Contry Auth] Erreur de récupération du badge : " + error.getMessage());
            return null;
        });
    }

    private static void loadMinecraftSkin(ServerPlayer player) {
        CompletableFuture.supplyAsync(() -> {
            try {
                return WarContryAuthAPI.getMinecraftSkin(player.getUUID());
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        }).thenAccept(result -> player.server.execute(() -> {
            if (player.isRemoved()) return;
            try {
                String skinUrl = "";
                if (result.has("hasSkin") && result.get("hasSkin").getAsBoolean()
                        && result.has("skinUrl") && !result.get("skinUrl").isJsonNull()) {
                    skinUrl = result.get("skinUrl").getAsString();
                    if (!skinUrl.startsWith("https://")
                            || !skinUrl.contains("/storage/v1/object/public/minecraft-skins/")) {
                        throw new IllegalArgumentException("URL de skin Supabase non sécurisée ou invalide.");
                    }
                }

                SKIN_CACHE.put(player.getUUID(), skinUrl);
                WarContryAuthNetwork.CHANNEL.send(
                        PacketDistributor.ALL.noArg(),
                        new WarContryAuthSkinPacket(player.getUUID(), skinUrl)
                );
                System.out.println("[War Contry Auth] Skin transmis aux clients pour "
                        + player.getGameProfile().getName()
                        + (skinUrl.isEmpty() ? " (skin par défaut)" : " (skin personnalisé)"));
            } catch (Exception exception) {
                System.err.println("[War Contry Auth] Erreur de synchronisation du skin : "
                        + exception.getMessage());
            }
        })).exceptionally(error -> {
            System.err.println("[War Contry Auth] Erreur de récupération du skin : " + error.getMessage());
            return null;
        });
    }

    private static void teleportAfterAuthentication(ServerPlayer player) {
        try {
            ResourceLocation dimensionId = ResourceLocation.tryParse(
                    WarContryAuthConfig.TELEPORT_DIMENSION.get()
            );
            if (dimensionId == null) {
                System.err.println("[War Contry Auth] Dimension de téléportation invalide.");
                return;
            }

            ResourceKey<Level> dimensionKey = ResourceKey.create(Registries.DIMENSION, dimensionId);
            ServerLevel targetLevel = player.server.getLevel(dimensionKey);
            if (targetLevel == null) {
                System.err.println("[War Contry Auth] Dimension introuvable : " + dimensionId);
                return;
            }

            player.teleportTo(
                    targetLevel,
                    WarContryAuthConfig.TELEPORT_X.get(),
                    WarContryAuthConfig.TELEPORT_Y.get(),
                    WarContryAuthConfig.TELEPORT_Z.get(),
                    player.getYRot(),
                    player.getXRot()
            );
            System.out.println("[War Contry Auth] Téléportation après authentification : "
                    + player.getGameProfile().getName());
        } catch (Exception exception) {
            System.err.println("[War Contry Auth] Erreur de téléportation : " + exception.getMessage());
        }
    }


    @SubscribeEvent
    public static void onPlayerNameFormat(PlayerEvent.NameFormat event) {
        String username = WarContryAuthManager.getWarContryUsername(event.getEntity().getUUID());
        if (username != null && !username.isBlank()) {
            event.setDisplayname(WarContryAuthManager.formatPlayerName(event.getEntity().getUUID(), username));
        }
    }

    @SubscribeEvent
    public static void onPlayerTabListNameFormat(PlayerEvent.TabListNameFormat event) {
        String username = WarContryAuthManager.getWarContryUsername(event.getEntity().getUUID());
        if (username != null && !username.isBlank()) {
            event.setDisplayName(WarContryAuthManager.formatPlayerName(event.getEntity().getUUID(), username));
        }
    }

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        WarContryAuthManager.unauthenticate(player.getUUID());
        for (Map.Entry<UUID, String> entry : SKIN_CACHE.entrySet()) {
            WarContryAuthNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new WarContryAuthSkinPacket(entry.getKey(), entry.getValue())
            );
        }
        SocketAddress remoteAddress = player.connection.connection.getRemoteAddress();
        InetSocketAddress inetAddress = remoteAddress instanceof InetSocketAddress address ? address : null;

        CompletableFuture.supplyAsync(() -> {
            try {
                return WarContryAuthAPI.checkMinecraftLink(player.getUUID());
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        }).thenAccept(linkResult -> player.server.execute(() -> {
            if (player.isRemoved()) return;

            boolean linked = linkResult.has("linked") && linkResult.get("linked").getAsBoolean();
            if (linked) {
                setWarContryUsername(player, linkResult);
            }

            if (linked && inetAddress != null && WarContryAuthTrustManager.isTrusted(player.getUUID(), inetAddress.getAddress())) {
                WarContryAuthManager.authenticate(player.getUUID());
                System.out.println("[War Contry Auth] IP de confiance : " + player.getGameProfile().getName());
                return;
            }

            if (linked) {
                System.out.println("[War Contry Auth] Nouvelle IP à vérifier : " + player.getGameProfile().getName());

                CompletableFuture.supplyAsync(() -> {
                    try {
                        return WarContryAuthAPI.createIpVerificationCode(player.getUUID(), player.getGameProfile().getName());
                    } catch (Exception exception) {
                        throw new RuntimeException(exception);
                    }
                }).thenAccept(code -> player.server.execute(() -> {
                    if (player.isRemoved()) return;
                    WarContryAuthNetwork.CHANNEL.send(
                            PacketDistributor.PLAYER.with(() -> player),
                            new WarContryAuthOpenScreenPacket(code)
                    );
                    System.out.println("[War Contry Auth] Code de vérification IP généré pour : " + player.getGameProfile().getName());

                    CompletableFuture.runAsync(() -> {
                        long deadline = System.currentTimeMillis() + 5 * 60 * 1000L;
                        while (System.currentTimeMillis() < deadline && !player.isRemoved()) {
                            try {
                                Thread.sleep(5000L);
                                var verification = WarContryAuthAPI.checkIpVerification(player.getUUID());
                                if (verification.has("verified") && verification.get("verified").getAsBoolean()) {
                                    player.server.execute(() -> {
                                        if (player.isRemoved()) return;
                                        boolean stored = inetAddress != null && WarContryAuthTrustManager.addTrustedIp(player.getUUID(), inetAddress.getAddress());
                                        if (stored) {
                                            setWarContryUsername(player, linkResult);
                                            WarContryAuthManager.authenticate(player.getUUID());
                                            teleportAfterAuthentication(player);
                                            WarContryAuthNetwork.CHANNEL.send(
                                                    PacketDistributor.PLAYER.with(() -> player),
                                                    new WarContryAuthCloseScreenPacket()
                                            );
                                            System.out.println("[War Contry Auth] Nouvelle IP approuvée et enregistrée : " + player.getGameProfile().getName());
                                        } else {
                                            System.err.println("[War Contry Auth] Validation reçue mais limite des IP de confiance atteinte ou IP indisponible pour " + player.getGameProfile().getName());
                                        }
                                    });
                                    return;
                                }
                            } catch (Exception exception) {
                                System.err.println("[War Contry Auth] Vérification de l'approbation IP : " + exception.getMessage());
                            }
                        }
                    });
                })).exceptionally(error -> {
                    System.err.println("[War Contry Auth] Erreur création code IP : " + error.getMessage());
                    return null;
                });
                return;
            }

            CompletableFuture.supplyAsync(() -> {
                try {
                    return WarContryAuthAPI.createLinkCode(player.getUUID(), player.getGameProfile().getName());
                } catch (Exception exception) {
                    throw new RuntimeException(exception);
                }
            }).thenAccept(code -> player.server.execute(() -> {
                if (player.isRemoved()) return;
                WarContryAuthNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> player),
                        new WarContryAuthOpenScreenPacket(code)
                );
                System.out.println("[War Contry Auth] Code généré pour : " + player.getGameProfile().getName());

                CompletableFuture.runAsync(() -> {
                    long deadline = System.currentTimeMillis() + 5 * 60 * 1000L;
                    while (System.currentTimeMillis() < deadline && !player.isRemoved()) {
                        try {
                            Thread.sleep(5000L);
                            var status = WarContryAuthAPI.checkMinecraftLink(player.getUUID());
                            if (status.has("linked") && status.get("linked").getAsBoolean()) {
                                player.server.execute(() -> {
                                    if (player.isRemoved()) return;
                                    setWarContryUsername(player, status);
                                    WarContryAuthManager.authenticate(player.getUUID());
                                    teleportAfterAuthentication(player);
                                    WarContryAuthNetwork.CHANNEL.send(
                                            PacketDistributor.PLAYER.with(() -> player),
                                            new WarContryAuthCloseScreenPacket()
                                    );
                                    System.out.println("[War Contry Auth] Compte lié et joueur authentifié : " + player.getGameProfile().getName());
                                });
                                return;
                            }
                        } catch (Exception exception) {
                            System.err.println("[War Contry Auth] Vérification de la liaison : " + exception.getMessage());
                        }
                    }
                });
            })).exceptionally(error -> {
                System.err.println("[War Contry Auth] Erreur de génération du code : " + error.getMessage());
                return null;
            });
        })).exceptionally(error -> {
            System.err.println("[War Contry Auth] Erreur de vérification du compte : " + error.getMessage());
            return null;
        });
    }

    @SubscribeEvent
    public static void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        WarContryAuthManager.unauthenticate(player.getUUID());
        WarContryAuthManager.removeWarContryUsername(player.getUUID());
        SKIN_CACHE.remove(player.getUUID());
        WarContryAuthNetwork.CHANNEL.send(
                PacketDistributor.ALL.noArg(),
                new WarContryAuthSkinPacket(player.getUUID(), "")
        );
        System.out.println("[War Contry Auth] Déconnexion : " + player.getGameProfile().getName());
    }
}
