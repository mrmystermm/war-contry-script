package com.warcontry.auth;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;

public class WarContryAuthNetwork {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(
                    new ResourceLocation("warcountryauth", "main"),
                    () -> PROTOCOL_VERSION,
                    PROTOCOL_VERSION::equals,
                    PROTOCOL_VERSION::equals
            );

    private static boolean registered = false;

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(
                0,
                WarContryAuthLoginPacket.class,
                WarContryAuthLoginPacket::encode,
                WarContryAuthLoginPacket::decode,
                WarContryAuthLoginPacket::handle,
                Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER)
        );

        CHANNEL.registerMessage(
                1,
                WarContryAuthOpenScreenPacket.class,
                WarContryAuthOpenScreenPacket::encode,
                WarContryAuthOpenScreenPacket::decode,
                WarContryAuthOpenScreenPacket::handle,
                Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                2,
                WarContryAuthCloseScreenPacket.class,
                WarContryAuthCloseScreenPacket::encode,
                WarContryAuthCloseScreenPacket::decode,
                WarContryAuthCloseScreenPacket::handle,
                Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                3,
                WarContryAuthSkinPacket.class,
                WarContryAuthSkinPacket::encode,
                WarContryAuthSkinPacket::decode,
                WarContryAuthSkinPacket::handle,
                Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                4,
                WarContryAuthBadgePacket.class,
                WarContryAuthBadgePacket::encode,
                WarContryAuthBadgePacket::decode,
                WarContryAuthBadgePacket::handle,
                Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
        );
    }
}