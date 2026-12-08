package com.warcontry.auth;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Synchronise le badge sélectionné d'un joueur vers les clients connectés. */
public class WarContryAuthBadgePacket {
    private final UUID playerId;
    private final String label;
    private final int color;

    public WarContryAuthBadgePacket(UUID playerId, String label, int color) {
        this.playerId = playerId;
        this.label = label == null ? "" : label;
        this.color = color;
    }

    public static void encode(WarContryAuthBadgePacket packet, FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.playerId);
        buffer.writeUtf(packet.label, 64);
        buffer.writeInt(packet.color);
    }

    public static WarContryAuthBadgePacket decode(FriendlyByteBuf buffer) {
        return new WarContryAuthBadgePacket(buffer.readUUID(), buffer.readUtf(64), buffer.readInt());
    }

    public static void handle(WarContryAuthBadgePacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> WarContryAuthClientBadgeManager.setBadge(packet.playerId, packet.label, packet.color)
        ));
        context.setPacketHandled(true);
    }
}
