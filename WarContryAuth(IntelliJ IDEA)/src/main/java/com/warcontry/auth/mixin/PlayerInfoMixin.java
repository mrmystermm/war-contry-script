package com.warcontry.auth.mixin;

import com.warcontry.auth.WarContryAuthClientSkinManager;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {
    @Inject(method = "getSkinLocation", at = @At("HEAD"), cancellable = true)
    private void warcountryauth$useCustomSkin(CallbackInfoReturnable<ResourceLocation> callback) {
        PlayerInfo info = (PlayerInfo) (Object) this;
        ResourceLocation customSkin = WarContryAuthClientSkinManager.getSkin(info.getProfile().getId());
        if (customSkin != null) {
            callback.setReturnValue(customSkin);
        }
    }
}
