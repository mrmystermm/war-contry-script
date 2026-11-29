package com.warcontry.auth;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class WarContryAuthCloseScreenPacket {

    public static void encode(
            WarContryAuthCloseScreenPacket packet,
            net.minecraft.network.FriendlyByteBuf buffer
    ) {
    }

    public static WarContryAuthCloseScreenPacket decode(
            net.minecraft.network.FriendlyByteBuf buffer
    ) {
        return new WarContryAuthCloseScreenPacket();
    }

    public static void handle(
            WarContryAuthCloseScreenPacket packet,
            Supplier<NetworkEvent.Context> context
    ) {
        context.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                    if (Minecraft.getInstance().screen instanceof WarContryAuthScreen) {
                        Minecraft.getInstance().setScreen(null);
                    }
                })
        );
        context.get().setPacketHandled(true);
    }
}
