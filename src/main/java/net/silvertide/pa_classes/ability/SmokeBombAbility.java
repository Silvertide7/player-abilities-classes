package net.silvertide.pa_classes.ability;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.phys.Vec3;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.event.SmokeBombEventHandlers;
import net.silvertide.pa_classes.event.StealthEventHandlers;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;
import net.silvertide.player_abilities.api.AbilityTickJobs;
import net.silvertide.player_abilities.api.AbilityUseType;
import net.silvertide.player_abilities.api.ActiveAbility;

import java.util.concurrent.atomic.AtomicInteger;

public final class SmokeBombAbility extends ActiveAbility {
    public static final TagKey<EntityType<?>> SMOKE_BOMB_IMMUNE =
            TagKey.create(Registries.ENTITY_TYPE, PAClasses.id("smoke_bomb_immune"));
    public static final int RETARGET_BLOCKED_TICKS_AT_LEVEL_2 = 100;
    private static final double BLIND_RADIUS_BLOCKS = 9.0;
    private static final int BLINDNESS_TICKS = 60;
    private static final int BURST_LARGE_SMOKE_PARTICLES = 60;
    private static final int BURST_CAMPFIRE_SMOKE_PARTICLES = 25;
    private static final double BURST_SPREAD_BLOCKS = 1.2;
    private static final double BURST_SPEED = 0.05;
    private static final int LINGERING_CLOUD_PUFF_INTERVAL_TICKS = 10;
    private static final int LINGERING_CLOUD_PUFFS = 6;
    private static final int LINGERING_CLOUD_PARTICLES_PER_PUFF = 12;
    private static final double LINGERING_CLOUD_SPREAD_BLOCKS = 1.5;
    private static final float POP_SOUND_VOLUME = 1.0f;
    private static final float POP_SOUND_PITCH = 0.6f;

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
        return AbilityUseType.INSTANT;
    }

    @Override
    public int getCooldownTicks(int level) {
        return byLevel(level, 12000, 9600);
    }

    public static int concealmentAfterBomb(int level) {
        return byLevel(level, 50, 70);
    }

    @Override
    public boolean canUse(ServerPlayer player, int level) {
        return AbilityAPI.getPassiveLevel(player, ClassAbilities.STEALTH.get()) > 0;
    }

    @Override
    public Component getUseFailureMessage(ServerPlayer player, int level) {
        return Component.translatable("message.pa_classes.smoke_bomb_needs_stealth");
    }

    @Override
    public void onUse(ServerPlayer player, int level) {
        for (Mob mob : StealthEventHandlers.mobsTargeting(player)) {
            if (!mob.getType().is(SMOKE_BOMB_IMMUNE)) {
                loseTarget(mob, player);
                if (level >= 2) {
                    SmokeBombEventHandlers.blockRetargeting(player, mob, RETARGET_BLOCKED_TICKS_AT_LEVEL_2);
                }
            }
        }
        for (Mob mob : mobsToBlind(player)) {
            mob.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS_TICKS), player);
        }
        StealthEventHandlers.reenterStealthWithConcealmentAtLeast(player, concealmentAfterBomb(level));
        burstSmoke(player);
    }

    private static Iterable<Mob> mobsToBlind(ServerPlayer player) {
        double radiusSquared = BLIND_RADIUS_BLOCKS * BLIND_RADIUS_BLOCKS;
        return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(BLIND_RADIUS_BLOCKS),
                mob -> mob.isAlive() && !mob.getType().is(SMOKE_BOMB_IMMUNE) && mob.distanceToSqr(player) <= radiusSquared);
    }

    private static void loseTarget(Mob mob, ServerPlayer player) {
        mob.targetSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning).forEach(WrappedGoal::stop);
        mob.setTarget(null);
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        if (mob.getBrain().isMemoryValue(MemoryModuleType.ANGRY_AT, player.getUUID())) {
            mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
        }
        if (mob instanceof NeutralMob neutralMob && neutralMob.isAngryAt(player)) {
            neutralMob.stopBeingAngry();
        }
        if (mob.getLastHurtByMob() == player) {
            mob.setLastHurtByMob(null);
        }
    }

    private static void burstSmoke(ServerPlayer player) {
        ServerLevel serverLevel = player.serverLevel();
        Vec3 cloudCenter = player.position().add(0.0, player.getBbHeight() / 2.0, 0.0);
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, cloudCenter.x, cloudCenter.y, cloudCenter.z,
                BURST_LARGE_SMOKE_PARTICLES, BURST_SPREAD_BLOCKS, BURST_SPREAD_BLOCKS, BURST_SPREAD_BLOCKS, BURST_SPEED);
        serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cloudCenter.x, cloudCenter.y, cloudCenter.z,
                BURST_CAMPFIRE_SMOKE_PARTICLES, BURST_SPREAD_BLOCKS, BURST_SPREAD_BLOCKS, BURST_SPREAD_BLOCKS, BURST_SPEED);
        serverLevel.playSound(null, cloudCenter.x, cloudCenter.y, cloudCenter.z,
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, POP_SOUND_VOLUME, POP_SOUND_PITCH);
        AtomicInteger puffsLeft = new AtomicInteger(LINGERING_CLOUD_PUFFS);
        AbilityTickJobs.schedule(player, LINGERING_CLOUD_PUFF_INTERVAL_TICKS, serverPlayer -> {
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cloudCenter.x, cloudCenter.y, cloudCenter.z,
                    LINGERING_CLOUD_PARTICLES_PER_PUFF, LINGERING_CLOUD_SPREAD_BLOCKS, LINGERING_CLOUD_SPREAD_BLOCKS,
                    LINGERING_CLOUD_SPREAD_BLOCKS, 0.0);
            return puffsLeft.decrementAndGet() > 0;
        });
    }
}
