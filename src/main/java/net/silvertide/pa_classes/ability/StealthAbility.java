package net.silvertide.pa_classes.ability;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.registry.ClassAttributes;
import net.silvertide.player_abilities.api.AbilityAPI;
import net.silvertide.player_abilities.api.AbilityResource;
import net.silvertide.player_abilities.api.AbilityResourceAmount;
import net.silvertide.player_abilities.api.AbilityResourceColors;
import net.silvertide.player_abilities.api.AbilityResourceCost;
import net.silvertide.player_abilities.api.AttributeGrant;
import net.silvertide.player_abilities.api.PassiveAbility;

import java.util.List;
import java.util.Optional;

public final class StealthAbility extends PassiveAbility {
    public static final ResourceLocation CLASS_CATEGORY = PAClasses.id("class");
    private static final int MAX_RAW_BRIGHTNESS = 15;
    private static final int CONCEALMENT_METER_MAX = 100;
    private static final int CONCEALMENT_NEEDED_TO_STAY_HIDDEN = 20;
    private static final int CONCEALMENT_NEVER_DECAYS = 0;
    private static final double BACKSTAB_BONUS_SCALE_AT_FULL_CONCEALMENT = 4.0;
    private static final double SNEAKING_SPEED_PER_CONCEALMENT_TIER_ABOVE_THRESHOLD = 0.05;
    private static final Optional<AbilityResource> CONCEALMENT_METER = Optional.of(new AbilityResource(
            CONCEALMENT_METER_MAX, CONCEALMENT_NEVER_DECAYS, CONCEALMENT_NEVER_DECAYS,
            new AbilityResourceColors(0xFF080C1F, 0xFF2F6BE0, 0xFF5C9DFF)));

    private final AbilityResourceCost fullConcealment =
            new AbilityResourceCost(this, AbilityResourceAmount.FULL, AbilityResourceAmount.NONE);

    @Override
    public ResourceLocation getCategory() {
        return CLASS_CATEGORY;
    }

    @Override
    public int getMaxLevel() {
        return 2;
    }

    @Override
    public List<AttributeGrant> getAttributeGrants(int level) {
        return List.of(
                new AttributeGrant(ClassAttributes.STEALTH_BACKSTAB_DAMAGE,
                        backstabDamageBonus(level), AttributeModifier.Operation.ADD_VALUE),
                new AttributeGrant(Attributes.SNEAKING_SPEED,
                        sneakingSpeedBonus(level), AttributeModifier.Operation.ADD_VALUE));
    }

    @Override
    public Optional<AbilityResource> getResource(int level) {
        return CONCEALMENT_METER;
    }

    @Override
    public void onResourceChanged(ServerPlayer player, int level, int oldValue, int newValue) {
        int tiers = concealmentTiersAboveThreshold(newValue);
        if (tiers == concealmentTiersAboveThreshold(oldValue)) {
            return;
        }
        AttributeInstance sneakingSpeed = player.getAttribute(Attributes.SNEAKING_SPEED);
        if (sneakingSpeed == null) {
            return;
        }
        sneakingSpeed.removeModifier(getId());
        if (tiers > 0) {
            sneakingSpeed.addTransientModifier(new AttributeModifier(getId(),
                    tiers * SNEAKING_SPEED_PER_CONCEALMENT_TIER_ABOVE_THRESHOLD, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static int concealmentTiersAboveThreshold(int concealment) {
        return Math.max(0, concealment / CONCEALMENT_NEEDED_TO_STAY_HIDDEN - 1);
    }

    public boolean hasConcealmentToStayHidden(Player player) {
        return AbilityAPI.getResourceValue(player, this) >= CONCEALMENT_NEEDED_TO_STAY_HIDDEN;
    }

    public boolean isConcealmentFull(Player player) {
        return AbilityAPI.meetsResourceCost(player, fullConcealment);
    }

    public int ticksPerConcealmentPoint(int level) {
        return byLevel(level, 4, 3);
    }

    public double backstabBonusScaleRisingFromOneAtThreshold(Player player) {
        return Mth.lerp(concealmentFractionAboveThreshold(player), 1.0, BACKSTAB_BONUS_SCALE_AT_FULL_CONCEALMENT);
    }

    public float concealmentFractionAboveThreshold(Player player) {
        int concealmentAboveThreshold = AbilityAPI.getResourceValue(player, this) - CONCEALMENT_NEEDED_TO_STAY_HIDDEN;
        return Mth.clamp(concealmentAboveThreshold
                / (float) (CONCEALMENT_METER_MAX - CONCEALMENT_NEEDED_TO_STAY_HIDDEN), 0.0f, 1.0f);
    }

    public int maxLightLevel(int level) {
        return byLevel(level, 10, MAX_RAW_BRIGHTNESS);
    }

    public int detectionRadiusBlocks(int level) {
        return byLevel(level, 9, 6);
    }

    private float backstabDamageBonus(int level) {
        return byLevel(level, 0.5f, 1.0f);
    }

    private float sneakingSpeedBonus(int level) {
        return byLevel(level, 0.3f, 0.5f);
    }
}
