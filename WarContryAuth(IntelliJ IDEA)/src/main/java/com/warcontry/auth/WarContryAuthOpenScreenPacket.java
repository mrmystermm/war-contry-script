
package com.warcontry.auth;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class WarContryAuthOpenScreenPacket {

    private final String linkCode;

    public WarContryAuthOpenScreenPacket() {
        this("");
    }

    public WarContryAuthOpenScreenPacket(String linkCode) {
        this.linkCode = linkCode == null ? "" : linkCode;
    }

    public static void encode(
            WarContryAuthOpenScreenPacket packet,
            net.minecraft.network.FriendlyByteBuf buffer
    ) {
        buffer.writeUtf(packet.linkCode, 16);
    }

    public static WarContryAuthOpenScreenPacket decode(
            net.minecraft.network.FriendlyByteBuf buffer
    ) {
        return new WarContryAuthOpenScreenPacket(buffer.readUtf(16));
    }

    public static void handle(
            WarContryAuthOpenScreenPacket packet,
            Supplier<NetworkEvent.Context> context
    ) {
        context.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        Minecraft.getInstance().setScreen(
                                new WarContryAuthScreen(packet.linkCode)
                        )
                )
        );

        context.get().setPacketHandled(true);
    }
}
