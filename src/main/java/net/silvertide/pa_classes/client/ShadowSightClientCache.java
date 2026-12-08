package net.silvertide.pa_classes.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.ability.ShadowSightAbility;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;

@EventBusSubscriber(modid = PAClasses.MOD_ID, value = Dist.CLIENT)
public final class ShadowSightClientCache {

    private static final float[] FOG_FAR_BY_LIGHT = { 12, 12, 12, 18, 18, 18, 24, 24, 24 };
    private static final int BRIGHTEST_LIGHT_WITH_SHADOW_SIGHT = FOG_FAR_BY_LIGHT.length - 1;
    private static final float[] FOG_FAR_MULTIPLIER_BY_LEVEL_BELOW_FOGLESS = { 1.0f, 2.0f };
    private static final float FOG_FAR_MULTIPLIER_AT_FULL_CONCEALMENT = 2.0f;
    private static final float EASE_FRACTION_PER_TICK = 0.25f;
    private static final float STRENGTH_CUTOFF = 0.01f;

    private static float strength = 0.0f;
    private static float fogStrength = 0.0f;
    private static float fogFar = 0.0f;

    private ShadowSightClientCache() {}

    public static float getStrength() {
        return strength;
    }

    public static boolean isFogActive() {
        return fogStrength > 0.0f;
    }

    public static float getFogStrength() {
        return fogStrength;
    }

    public static float getFogFar() {
        return fogFar;
    }

    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post event) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            strength = 0.0f;
            fogStrength = 0.0f;
            fogFar = 0.0f;
            return;
        }
        recomputeGate(player);
    }

    private static void recomputeGate(Player player) {
        int level = AbilityAPI.getPassiveLevel(player, ClassAbilities.SHADOW_SIGHT.get());
        boolean seeing = level >= ShadowSightAbility.LOWEST_LEVEL_THAT_SEES_WITHOUT_STEALTH
                || (level > 0 && ClassAbilities.STEALTH.get().hasConcealmentToStayHidden(player));
        boolean darkEnough = false;
        boolean fogged = false;
        if (seeing) {
            player.level().updateSkyBrightness();
            int light = player.level().getMaxLocalRawBrightness(player.blockPosition());
            darkEnough = light <= BRIGHTEST_LIGHT_WITH_SHADOW_SIGHT;
            fogged = darkEnough && level <= FOG_FAR_MULTIPLIER_BY_LEVEL_BELOW_FOGLESS.length;
            if (fogged) {
                float targetFogFar = targetFogFar(player, light, level);
                fogFar = fogStrength == 0.0f
                        ? targetFogFar
                        : Mth.lerp(EASE_FRACTION_PER_TICK, fogFar, targetFogFar);
            }
        }
        strength = easedStrength(strength, darkEnough);
        fogStrength = easedStrength(fogStrength, fogged);
    }

    private static float easedStrength(float currentStrength, boolean active) {
        float eased = Mth.lerp(EASE_FRACTION_PER_TICK, currentStrength, active ? 1.0f : 0.0f);
        return !active && eased < STRENGTH_CUTOFF ? 0.0f : eased;
    }

    private static float targetFogFar(Player player, int light, int level) {
        float concealmentMultiplier = Mth.lerp(ClassAbilities.STEALTH.get().concealmentFractionAboveThreshold(player),
                1.0f, FOG_FAR_MULTIPLIER_AT_FULL_CONCEALMENT);
        return FOG_FAR_BY_LIGHT[light] * FOG_FAR_MULTIPLIER_BY_LEVEL_BELOW_FOGLESS[level - 1]
                * concealmentMultiplier;
    }
}
