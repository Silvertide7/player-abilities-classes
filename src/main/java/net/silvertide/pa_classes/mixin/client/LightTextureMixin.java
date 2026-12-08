package net.silvertide.pa_classes.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.LightTexture;
import net.silvertide.pa_classes.client.ShadowSightClientCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightTexture.class)
public class LightTextureMixin {

    @Unique
    private static final float SHADOW_SIGHT_DARK_FLOOR_BRIGHTNESS = 0.9f;

    @ModifyReturnValue(method = "getBrightness", at = @At("RETURN"))
    private static float pa_classes$raiseBrightnessToShadowSightFloor(float brightness) {
        return Math.max(brightness, SHADOW_SIGHT_DARK_FLOOR_BRIGHTNESS * ShadowSightClientCache.getStrength());
    }
}
