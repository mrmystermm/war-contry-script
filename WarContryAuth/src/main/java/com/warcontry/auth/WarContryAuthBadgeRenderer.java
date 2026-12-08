package com.warcontry.auth;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Affiche le badge et colore le pseudo au-dessus des joueurs. */
@Mod.EventBusSubscriber(modid = WarContryAuth.MOD_ID, value = Dist.CLIENT)
public final class WarContryAuthBadgeRenderer {
    private WarContryAuthBadgeRenderer() {}

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        WarContryAuthClientBadgeManager.Badge badge =
                WarContryAuthClientBadgeManager.getBadge(player.getUUID());
        if (badge == null) return;

        Component name = event.getContent().copy()
                .withStyle(style -> style.withColor(TextColor.fromRgb(badge.color())));
        Component prefix = Component.literal("[" + badge.label() + "] ")
                .withStyle(style -> style.withBold(true)
                        .withColor(TextColor.fromRgb(badge.color())));
        event.setContent(prefix.append(name));
    }
}
