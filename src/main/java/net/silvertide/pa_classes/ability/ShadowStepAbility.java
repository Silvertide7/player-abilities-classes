package net.silvertide.pa_classes.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;
import net.silvertide.player_abilities.api.AbilityResourceAmount;
import net.silvertide.player_abilities.api.AbilityResourceCost;
import net.silvertide.player_abilities.api.AbilityUseType;
import net.silvertide.player_abilities.api.ActiveAbility;
import net.silvertide.player_abilities.api.selection.SelectionAPI;

import java.util.Optional;
import java.util.stream.Stream;

public final class ShadowStepAbility extends ActiveAbility {
    private static final int NO_COOLDOWN = 0;
    private static final int CHARGE_TICKS = 20;
    private static final AbilityResourceAmount CONCEALMENT_NEEDED_AND_SPENT = AbilityResourceAmount.flat(70);
    private static final ResourceLocation LANDING_SELECTION_KEY = PAClasses.id("shadow_step_landing");
    private static final float LANDING_MARK_RADIUS_BLOCKS = 0.4f;
    private static final int LANDING_MARK_COLOR_RGB = 0x7B3FE4;
    private static final float LANDING_MARK_OPACITY = 0.4f;
    private static final int DARKEST_LIGHT_TOO_BRIGHT_TO_LAND_IN = 8;

    @Override
    public ResourceLocation getCategory() {
        return StealthAbility.CLASS_CATEGORY;
    }

    @Override
    public int getMaxLevel() {
        return 2;
    }

    @Override
    public AbilityUseType getUseType() {
        return AbilityUseType.CHARGED;
    }

    @Override
    public int getUseTicks(int level) {
        return CHARGE_TICKS;
    }

    @Override
    public int getCooldownTicks(int level) {
        return NO_COOLDOWN;
    }

    @Override
    public Optional<AbilityResourceCost> getResourceCost(int level) {
        return Optional.of(new AbilityResourceCost(ClassAbilities.STEALTH.get(),
                CONCEALMENT_NEEDED_AND_SPENT, CONCEALMENT_NEEDED_AND_SPENT));
    }

    @Override
    public boolean canUse(ServerPlayer player, int level) {
        Optional<Vec3> heldDestination = SelectionAPI.getSelectedGround(player, LANDING_SELECTION_KEY);
        if (heldDestination.isPresent()) {
            return canLandAt(player, heldDestination.get());
        }
        Optional<Vec3> aimedDestination = SelectionAPI.findGround(player, byLevel(level, 20, 40));
        if (aimedDestination.isEmpty()) {
            AbilityAPI.setUseData(player, "message.pa_classes.shadow_step_no_target");
            return false;
        }
        Vec3 aimedSpot = aimedDestination.get();
        Vec3 middleOfAimedBlock = new Vec3(Math.floor(aimedSpot.x) + 0.5, aimedSpot.y, Math.floor(aimedSpot.z) + 0.5);
        Optional<Vec3> landing = Stream.of(aimedSpot, middleOfAimedBlock)
                .filter(spot -> canLandAt(player, spot))
                .findFirst();
        landing.ifPresent(spot -> AbilityAPI.setUseData(player, spot));
        return landing.isPresent();
    }

    private static boolean isDarkEnough(ServerLevel serverLevel, Vec3 destination) {
        return serverLevel.getMaxLocalRawBrightness(BlockPos.containing(destination)) < DARKEST_LIGHT_TOO_BRIGHT_TO_LAND_IN;
    }

    @Override
    public void onUseStart(ServerPlayer player, int level) {
        if (AbilityAPI.getUseData(player) instanceof Vec3 destination) {
            SelectionAPI.selectGround(player, LANDING_SELECTION_KEY, destination,
                    LANDING_MARK_RADIUS_BLOCKS, LANDING_MARK_COLOR_RGB, LANDING_MARK_OPACITY, SelectionAPI.INFINITE_DURATION);
        }
    }

    private static boolean canLandAt(ServerPlayer player, Vec3 destination) {
        ServerLevel serverLevel = player.serverLevel();
        BlockPos landing = BlockPos.containing(destination);
        if (!serverLevel.getWorldBorder().isWithinBounds(landing)
                || !serverLevel.noCollision(player, player.getBoundingBox().move(destination.subtract(player.position())))) {
            AbilityAPI.setUseData(player, "message.pa_classes.shadow_step_no_room");
            return false;
        }
        if (!isDarkEnough(serverLevel, destination)) {
            AbilityAPI.setUseData(player, "message.pa_classes.shadow_step_too_bright");
            return false;
        }
        return true;
    }

    @Override
    public Component getUseFailureMessage(ServerPlayer player, int level) {
        return AbilityAPI.getUseData(player) instanceof String failureKey
                ? Component.translatable(failureKey)
                : Component.translatable("message.pa_classes.shadow_step_no_target");
    }

    @Override
    public void onUseComplete(ServerPlayer player, int level, boolean cancelled) {
        if (cancelled) {
            SelectionAPI.clear(player, LANDING_SELECTION_KEY);
        }
    }

    @Override
    public void onUseReleased(ServerPlayer player, int level) {
        Optional<Vec3> heldDestination = SelectionAPI.getSelectedGround(player, LANDING_SELECTION_KEY);
        SelectionAPI.clear(player, LANDING_SELECTION_KEY);
        if (heldDestination.isEmpty()) {
            return;
        }
        Vec3 destination = heldDestination.get();
        ServerLevel serverLevel = player.serverLevel();
        Vec3 origin = player.position();
        player.teleportTo(serverLevel, destination.x, destination.y, destination.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, origin.x, origin.y + 1, origin.z, 16, 0.3, 0.5, 0.3, 0.0);
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                destination.x, destination.y + 1, destination.z, 16, 0.3, 0.5, 0.3, 0.0);
        serverLevel.playSound(null, destination.x, destination.y, destination.z,
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.3f, 0.6f);
    }
}
