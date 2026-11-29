
package com.warcontry.auth;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = WarContryAuth.MOD_ID)
public class WarContryAuthEvents {

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {

        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        WarContryAuthManager.unauthenticate(player.getUUID());

        SocketAddress remoteAddress =
                player.connection.connection.getRemoteAddress();

        InetSocketAddress inetAddress =
                remoteAddress instanceof InetSocketAddress address
                        ? address
                        : null;

        CompletableFuture
                .supplyAsync(() -> {
                    try {
                        return WarContryAuthAPI.checkMinecraftLink(
                                player.getUUID()
                        );
                    } catch (Exception exception) {
                        throw new RuntimeException(exception);
                    }
                })
                .thenAccept(linkResult -> player.server.execute(() -> {

                    if (player.isRemoved()) {
                        return;
                    }

                    boolean linked = linkResult.has("linked")
                            && linkResult.get("linked").getAsBoolean();

                    if (linked && inetAddress != null
                            && WarContryAuthTrustManager.isTrusted(
                            player.getUUID(),
                            inetAddress.getAddress()
                    )) {

                        WarContryAuthManager.authenticate(player.getUUID());

                        System.out.println(
                                "[War Contry Auth] IP de confiance : "
                                        + player.getGameProfile().getName()
                        );

                        return;
                    }

                    if (linked) {
                        System.out.println(
                                "[War Contry Auth] Nouvelle IP à vérifier : "
                                        + player.getGameProfile().getName()
                        );

                        WarContryAuthNetwork.CHANNEL.send(
                                PacketDistributor.PLAYER.with(() -> player),
                                new WarContryAuthOpenScreenPacket("")
                        );

                        return;
                    }

                    CompletableFuture
                            .supplyAsync(() -> {
                                try {
                                    return WarContryAuthAPI.createLinkCode(
                                            player.getUUID(),
                                            player.getGameProfile().getName()
                                    );
                                } catch (Exception exception) {
                                    throw new RuntimeException(exception);
                                }
                            })
                            .thenAccept(code -> player.server.execute(() -> {

                                if (player.isRemoved()) {
                                    return;
                                }

                                WarContryAuthNetwork.CHANNEL.send(
                                        PacketDistributor.PLAYER.with(() -> player),
                                        new WarContryAuthOpenScreenPacket(code)
                                );

                                System.out.println(
                                        "[War Contry Auth] Code généré pour : "
                                                + player.getGameProfile().getName()
                                );
                            }))
                            .exceptionally(error -> {
                                System.err.println(
                                        "[War Contry Auth] Erreur de génération du code : "
                                                + error.getMessage()
                                );
                                return null;
                            });

                }))
                .exceptionally(error -> {
                    System.err.println(
                            "[War Contry Auth] Erreur de vérification du compte : "
                                    + error.getMessage()
                    );
                    return null;
                });
    }

    @SubscribeEvent
    public static void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {

        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        WarContryAuthManager.unauthenticate(player.getUUID());

        System.out.println(
                "[War Contry Auth] Déconnexion : "
                        + player.getGameProfile().getName()
        );
    }
}
