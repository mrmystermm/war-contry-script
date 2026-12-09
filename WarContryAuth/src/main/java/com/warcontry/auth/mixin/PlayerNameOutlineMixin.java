package com.warcontry.auth.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces the original draw call for War Contry nameplates with two non-overlapping
 * draws: the badge prefix normally, then the username using Minecraft's native outline.
 */
@Mixin(Font.class)
public abstract class PlayerNameOutlineMixin {
    private static final ThreadLocal<Boolean> WARCOUNTRY_OUTLINE_ACTIVE =
            ThreadLocal.withInitial(() -> false);

    @Inject(
            method = "drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private void warcountryauth$drawOutlinedRankName(
            FormattedCharSequence text,
            float x,
            float y,
            int color,
            boolean shadow,
            Matrix4f matrix,
            MultiBufferSource buffers,
            Font.DisplayMode displayMode,
            int backgroundColor,
            int packedLight,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (WARCOUNTRY_OUTLINE_ACTIVE.get()) return;

        final int[] count = {0};
        final boolean[] hasBadge = {false};
        final Style[] nameStyle = {null};

        text.accept((index, style, codePoint) -> {
            if (count[0] == 0 && codePoint >= 0xE000 && codePoint <= 0xE008) {
                hasBadge[0] = true;
            }
            if (count[0] >= 2 && nameStyle[0] == null) {
                nameStyle[0] = style;
            }
            count[0]++;
            return true;
        });

        if (!hasBadge[0] || count[0] <= 2 || nameStyle[0] == null) return;

        FormattedCharSequence prefix = slice(text, 0, 2);
        FormattedCharSequence username = slice(text, 2, count[0]);
        Font font = (Font) (Object) this;
        float usernameX = x + font.width(prefix);

        int usernameColor = nameStyle[0].getColor() == null
                ? color
                : nameStyle[0].getColor().getValue();
        int red = (usernameColor >> 16) & 0xFF;
        int green = (usernameColor >> 8) & 0xFF;
        int blue = usernameColor & 0xFF;
        int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
        int outlineColor = luminance < 145 ? 0xFFFFB52E : 0xFF202020;

        WARCOUNTRY_OUTLINE_ACTIVE.set(true);
        try {
            // Draw the badge exactly once with its own custom font and texture.
            font.drawInBatch(prefix, x, y, color, shadow, matrix, buffers,
                    displayMode, backgroundColor, packedLight);

            // Minecraft's native outline renderer draws the glyph edge and its fill
            // in one operation. The original full-name draw is cancelled below.
            font.drawInBatch8xOutline(username, usernameX, y, usernameColor,
                    outlineColor, matrix, buffers, packedLight);
        } finally {
            WARCOUNTRY_OUTLINE_ACTIVE.remove();
        }

        cir.setReturnValue(0);
    }

    private static FormattedCharSequence slice(
            FormattedCharSequence source, int start, int end
    ) {
        return sink -> {
            final int[] index = {0};
            source.accept((sourceIndex, style, codePoint) -> {
                int current = index[0]++;
                if (current < start) return true;
                if (current >= end) return false;
                return sink.accept(current - start, style, codePoint);
            });
            return true;
        };
    }
}
