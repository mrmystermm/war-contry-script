package com.warcontry.auth;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Envoie à chaque client l'URL du skin associé à un joueur. */
public class WarContryAuthSkinPacket {
    private final UUID playerId;
    private final String skinUrl;

    public WarContryAuthSkinPacket(UUID playerId, String skinUrl) {
        this.playerId = playerId;
        this.skinUrl = skinUrl == null ? "" : skinUrl;
    }

    public static void encode(WarContryAuthSkinPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.playerId);
        buffer.writeUtf(packet.skinUrl, 2048);
    }

    public static WarContryAuthSkinPacket decode(FriendlyByteBuf buffer) {
        return new WarContryAuthSkinPacket(buffer.readUUID(), buffer.readUtf(2048));
    }

    public static void handle(WarContryAuthSkinPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> WarContryAuthClientSkinManager.setSkin(packet.playerId, packet.skinUrl)
        ));
        context.setPacketHandled(true);
    }
}
