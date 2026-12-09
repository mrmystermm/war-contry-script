package com.warcontry.auth.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds a contrast outline only to the username portion of War Contry badge names.
 * The badge glyph and its spacing are left untouched.
 */
@Mixin(Font.class)
public abstract class PlayerNameOutlineMixin {

    @Inject(
            method = "drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
            at = @At("HEAD")
    )
    private void warcountryauth$outlineRankUsername(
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
        final boolean[] badgeFound = {false};
        final int[] prefixGlyphsRemaining = {0};
        final StringBuilder username = new StringBuilder();
        final Style[] usernameStyle = {null};

        text.accept((index, style, codePoint) -> {
            if (!badgeFound[0]) {
                if (codePoint >= 0xE000 && codePoint <= 0xE008) {
                    badgeFound[0] = true;
                    prefixGlyphsRemaining[0] = 2; // badge plaque + separating space
                }
                return true;
            }

            if (prefixGlyphsRemaining[0] > 0) {
                prefixGlyphsRemaining[0]--;
                return true;
            }

            if (usernameStyle[0] == null) {
                usernameStyle[0] = style;
            }
            username.appendCodePoint(codePoint);
            return true;
        });

        if (!badgeFound[0] || username.isEmpty() || usernameStyle[0] == null) {
            return;
        }

        int usernameColor = usernameStyle[0].getColor() == null
                ? 0xFFFFFF
                : usernameStyle[0].getColor().getValue();

        // Dark names get a warm gold/orange outline; bright names get a dark outline.
        int red = (usernameColor >> 16) & 0xFF;
        int green = (usernameColor >> 8) & 0xFF;
        int blue = usernameColor & 0xFF;
        int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
        int outlineColor = luminance < 145 ? 0xFFFFB52E : 0xFF202020;

        final int[] prefixCount = {0};
        FormattedCharSequence prefix = sink -> text.accept((index, style, codePoint) -> {
            if (prefixCount[0] >= 2) {
                return false;
            }
            boolean accepted = sink.accept(prefixCount[0], style, codePoint);
            prefixCount[0]++;
            return accepted && prefixCount[0] < 2;
        });

        Font font = (Font) (Object) this;
        float usernameX = x + font.width(prefix);
        FormattedCharSequence usernameSequence =
                FormattedCharSequence.forward(username.toString(), usernameStyle[0]);

        font.drawInBatch8xOutline(
                usernameSequence,
                usernameX,
                y,
                usernameColor,
                outlineColor,
                matrix,
                buffers,
                packedLight
        );
    }
}
