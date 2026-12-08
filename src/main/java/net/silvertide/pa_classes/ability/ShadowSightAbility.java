package net.silvertide.pa_classes.ability;

import net.minecraft.resources.ResourceLocation;
import net.silvertide.player_abilities.api.PassiveAbility;

public final class ShadowSightAbility extends PassiveAbility {
    public static final int LOWEST_LEVEL_THAT_SEES_WITHOUT_STEALTH = 3;

    @Override
    public ResourceLocation getCategory() {
        return StealthAbility.CLASS_CATEGORY;
    }

    @Override
    public int getMaxLevel() {
        return 3;
    }
}
