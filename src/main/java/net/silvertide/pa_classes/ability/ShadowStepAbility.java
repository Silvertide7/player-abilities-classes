package net.silvertide.pa_classes.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;
import net.silvertide.player_abilities.api.AbilityResourceAmount;
import net.silvertide.player_abilities.api.AbilityResourceCost;
import net.silvertide.player_abilities.api.AbilityUseType;
import net.silvertide.player_abilities.api.ActiveAbility;

import java.util.Optional;

public final class ShadowStepAbility extends ActiveAbility {
    private static final int NO_COOLDOWN = 0;
    private static final int CHARGE_TICKS = 20;
    private static final AbilityResourceAmount CONCEALMENT_NEEDED_AND_SPENT = AbilityResourceAmount.flat(70);
    private static final int LANDING_MARK_PARTICLES_PER_TICK = 2;
    private static final double LANDING_MARK_RADIUS_BLOCKS = 0.3;
    private static final double LANDING_MARK_HEIGHT_ABOVE_FLOOR_BLOCKS = 0.1;
    private static final int DARKEST_LIGHT_TOO_BRIGHT_TO_LAND_IN = 8;
    private static final int FURTHEST_DROP_TO_FOOTING_BLOCKS = 4;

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
        ServerLevel serverLevel = player.serverLevel();
        Vec3 eyePosition = player.getEyePosition();
        Vec3 reachEnd = eyePosition.add(player.getViewVector(1.0f).scale(byLevel(level, 20, 40)));
        BlockHitResult hit = serverLevel.clip(new ClipContext(eyePosition, reachEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            AbilityAPI.setUseData(player, "message.pa_classes.shadow_step_no_target");
            return false;
        }
        BlockPos landing = hit.getBlockPos().relative(hit.getDirection());
        for (int dropped = 0; dropped < FURTHEST_DROP_TO_FOOTING_BLOCKS && hasNoFooting(serverLevel, landing); dropped++) {
            landing = landing.below();
        }
        Vec3 destination = Vec3.atBottomCenterOf(landing);
        if (hasNoFooting(serverLevel, landing)
                || !serverLevel.getWorldBorder().isWithinBounds(landing)
                || !serverLevel.noCollision(player, player.getBoundingBox().move(destination.subtract(player.position())))) {
            AbilityAPI.setUseData(player, "message.pa_classes.shadow_step_no_room");
            return false;
        }
        if (serverLevel.getMaxLocalRawBrightness(landing) >= DARKEST_LIGHT_TOO_BRIGHT_TO_LAND_IN) {
            AbilityAPI.setUseData(player, "message.pa_classes.shadow_step_too_bright");
            return false;
        }
        AbilityAPI.setUseData(player, destination);
        return true;
    }

    @Override
    public Component getUseFailureMessage(ServerPlayer player, int level) {
        return AbilityAPI.getUseData(player) instanceof String failureKey
                ? Component.translatable(failureKey)
                : Component.translatable("message.pa_classes.shadow_step_no_target");
    }

    @Override
    public void onUseTick(ServerPlayer player, int level, int elapsedTicks, int totalTicks) {
        if (AbilityAPI.getUseData(player) instanceof Vec3 destination) {
            player.serverLevel().sendParticles(player, ParticleTypes.SOUL_FIRE_FLAME, true,
                    destination.x, destination.y + LANDING_MARK_HEIGHT_ABOVE_FLOOR_BLOCKS, destination.z,
                    LANDING_MARK_PARTICLES_PER_TICK, LANDING_MARK_RADIUS_BLOCKS, 0.0, LANDING_MARK_RADIUS_BLOCKS, 0.0);
        }
    }

    @Override
    public void onUseReleased(ServerPlayer player, int level) {
        if (!(AbilityAPI.getUseData(player) instanceof Vec3 destination)) {
            return;
        }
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

    private static boolean hasNoFooting(ServerLevel serverLevel, BlockPos landing) {
        return serverLevel.getBlockState(landing.below()).getCollisionShape(serverLevel, landing.below()).isEmpty();
    }
}
