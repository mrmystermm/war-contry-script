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

        final int[] index = {0};
        final int[] badgeIndex = {-1};
        final int[] usernameStart = {-1};
        final int[] usernameEnd = {-1};
        final Style[] usernameStyle = {null};

        // In chat, Minecraft wraps the display name in angle brackets:
        // "<[badge] username> message". Therefore the badge is not always
        // the first character of the rendered sequence.
        text.accept((sourceIndex, style, codePoint) -> {
            int current = index[0]++;
            if (badgeIndex[0] < 0 && codePoint >= 0xE000 && codePoint <= 0xE008) {
                badgeIndex[0] = current;
                usernameStart[0] = current + 2; // badge glyph + separating space
                return true;
            }

            if (usernameStart[0] >= 0 && usernameEnd[0] < 0) {
                if (codePoint == '>') {
                    usernameEnd[0] = current;
                    return false;
                }
                if (current >= usernameStart[0] && usernameStyle[0] == null) {
                    usernameStyle[0] = style;
                }
            }
            return true;
        });

        if (badgeIndex[0] < 0 || usernameStart[0] < 0 || usernameStyle[0] == null) return;

        int end = usernameEnd[0] >= 0 ? usernameEnd[0] : index[0];
        if (end <= usernameStart[0]) return;

        FormattedCharSequence before = slice(text, 0, usernameStart[0]);
        FormattedCharSequence username = slice(text, usernameStart[0], end);
        FormattedCharSequence after = usernameEnd[0] >= 0
                ? slice(text, usernameEnd[0], index[0])
                : sink -> true;

        Font font = (Font) (Object) this;
        float usernameX = x + font.width(before);
        float afterX = usernameX + font.width(username);

        int usernameColor = usernameStyle[0].getColor() == null
                ? color
                : usernameStyle[0].getColor().getValue();
        int red = (usernameColor >> 16) & 0xFF;
        int green = (usernameColor >> 8) & 0xFF;
        int blue = usernameColor & 0xFF;
        int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
        int outlineColor = luminance < 145 ? 0xFFFFB52E : 0xFF202020;

        WARCOUNTRY_OUTLINE_ACTIVE.set(true);
        try {
            if (usernameStart[0] > 0) {
                font.drawInBatch(before, x, y, color, shadow, matrix, buffers,
                        displayMode, backgroundColor, packedLight);
            }

            font.drawInBatch8xOutline(username, usernameX, y, usernameColor,
                    outlineColor, matrix, buffers, packedLight);

            if (usernameEnd[0] >= 0 && usernameEnd[0] < index[0]) {
                font.drawInBatch(after, afterX, y, color, shadow, matrix, buffers,
                        displayMode, backgroundColor, packedLight);
            }
        } finally {
            WARCOUNTRY_OUTLINE_ACTIVE.remove();
        }

        cir.setReturnValue(font.width(text));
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
