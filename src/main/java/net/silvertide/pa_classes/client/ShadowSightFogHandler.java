package net.silvertide.pa_classes.client;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.silvertide.pa_classes.PAClasses;

@EventBusSubscriber(modid = PAClasses.MOD_ID, value = Dist.CLIENT)
public final class ShadowSightFogHandler {

    private static final float FOG_NEAR_FRACTION_OF_FAR = 0.5f;
    private static final float TINT_RED = 0.03f;
    private static final float TINT_GREEN = 0.06f;
    private static final float TINT_BLUE = 0.20f;

    private ShadowSightFogHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void yieldToFogAlreadyOverriddenElseApplyShadowSightFog(ViewportEvent.RenderFog event) {
        if (!ShadowSightClientCache.isFogActive()) {
            return;
        }
        float strength = ShadowSightClientCache.getFogStrength();
        float fogFar = ShadowSightClientCache.getFogFar();
        float currentNear = event.getNearPlaneDistance();
        float currentFar = event.getFarPlaneDistance();
        event.setNearPlaneDistance(Math.min(currentNear, Mth.lerp(strength, currentNear, fogFar * FOG_NEAR_FRACTION_OF_FAR)));
        event.setFarPlaneDistance(Math.min(currentFar, Mth.lerp(strength, currentFar, fogFar)));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tintFogBeforeOtherTintsOverrideIt(ViewportEvent.ComputeFogColor event) {
        if (event.getCamera().getFluidInCamera() != FogType.NONE || !ShadowSightClientCache.isFogActive()) {
            return;
        }
        float strength = ShadowSightClientCache.getFogStrength();
        event.setRed(Mth.lerp(strength, event.getRed(), TINT_RED));
        event.setGreen(Mth.lerp(strength, event.getGreen(), TINT_GREEN));
        event.setBlue(Mth.lerp(strength, event.getBlue(), TINT_BLUE));
    }
}
