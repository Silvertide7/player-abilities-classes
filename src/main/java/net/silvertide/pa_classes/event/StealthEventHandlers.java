package net.silvertide.pa_classes.event;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.ability.StealthAbility;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.pa_classes.registry.ClassAttributes;
import net.silvertide.player_abilities.api.AbilityAPI;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = PAClasses.MOD_ID)
public final class StealthEventHandlers {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation RELICS_VANISHING_ID = ResourceLocation.fromNamespaceAndPath("relics", "vanishing");
    private static final int STEALTH_LOCKOUT_TICKS = 200;
    private static final long NO_LOCKOUT_START_TICK = Long.MIN_VALUE / 2;
    private static final int DETECTION_INTERVAL_TICKS = 5;
    private static final int CONCEALMENT_LOST_PER_TWO_DETECTIONS_WHILE_SEEN_OR_IN_BRIGHT_LIGHT = 15;
    private static final int CONCEALMENT_LOST_PER_DETECTION_WHILE_STANDING = 3;
    private static final int CONCEALMENT_LOST_PER_DETECTION_WHILE_SPRINTING = 5;
    private static final int STEALTH_EFFECT_DURATION_TICKS = 40;
    private static final int STEALTH_EFFECT_REFRESH_BELOW_TICKS = 20;
    private static final double DETECTION_FACING_DOT_THRESHOLD = 0.5;
    private static final float STEALTH_ENTERED_SOUND_VOLUME = 0.3f;
    private static final float STEALTH_ENTERED_SOUND_PITCH = 1.2f;
    private static final float STEALTH_BROKEN_SOUND_VOLUME = 0.2f;
    private static final float STEALTH_BROKEN_SOUND_PITCH = 1.4f;
    private static final double BACKSTAB_BEHIND_DOT_THRESHOLD = -0.45;
    private static final int CONCEALMENT_LOST_PER_POINT_OF_ENVIRONMENTAL_DAMAGE = 5;
    private static final Set<ResourceKey<DamageType>> ENVIRONMENTAL_DAMAGE_THAT_DRAINS_CONCEALMENT = Set.of(
            DamageTypes.FALL, DamageTypes.IN_FIRE, DamageTypes.ON_FIRE, DamageTypes.LAVA, DamageTypes.HOT_FLOOR,
            DamageTypes.CAMPFIRE, DamageTypes.MAGIC, DamageTypes.STARVE);

    private static final Map<UUID, StealthState> STATES = new HashMap<>();
    private static final Map<UUID, Set<Mob>> MOBS_THAT_MAY_BE_TARGETING_PLAYER = new HashMap<>();
    private static Holder<MobEffect> stealthEffect;

    private static final class StealthState {
        private long lockoutStartTick = NO_LOCKOUT_START_TICK;
        private boolean stealthed;
        private boolean seenOrInBrightLight;
        private boolean holdsConcealment;
        private boolean appliedStealthEffect;
    }

    private StealthEventHandlers() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        StealthState state = STATES.get(player.getUUID());
        boolean crouching = player.isCrouching();
        if (!crouching && (state == null || !state.holdsConcealment)) {
            return;
        }
        if (player.isSpectator()) {
            stopConcealing(player, state);
            return;
        }
        StealthAbility stealth = ClassAbilities.STEALTH.get();
        int level = AbilityAPI.getPassiveLevel(player, stealth);
        if (level == 0) {
            stopConcealing(player, state);
            return;
        }
        if (state == null) {
            state = new StealthState();
            STATES.put(player.getUUID(), state);
        }
        if (state.stealthed) {
            refreshStealthEffect(player, state);
        }
        boolean detectionDue = player.tickCount % DETECTION_INTERVAL_TICKS == 0;
        boolean concealmentPointDue = crouching && player.tickCount % stealth.ticksPerConcealmentPoint(level) == 0;
        if (!detectionDue && !concealmentPointDue) {
            return;
        }
        if (!state.stealthed && isLockedOut(player, state)) {
            clearConcealment(player, state);
            return;
        }
        if (state.stealthed && !stealth.hasConcealmentToStayHidden(player)) {
            breakStealth(player);
            return;
        }
        if (detectionDue) {
            state.seenOrInBrightLight = isInBrightLight(player, stealth.maxLightLevel(level))
                    || isDetectedByNearbyEnemy(player, stealth.detectionRadiusBlocks(level))
                    || isWatchedByMobTargetingThem(player);
            int concealmentLost = (state.seenOrInBrightLight ? concealmentLostToBeingSeenOrInBrightLightThisDetection(player) : 0)
                    + concealmentLostToPosture(player, crouching);
            if (concealmentLost > 0 && state.holdsConcealment) {
                AbilityAPI.addResourceValue(player, stealth, -concealmentLost);
                state.holdsConcealment = AbilityAPI.getResourceValue(player, stealth) > 0;
            }
        }
        if (concealmentPointDue && !state.seenOrInBrightLight && !stealth.isConcealmentFull(player)) {
            AbilityAPI.addResourceValue(player, stealth, 1);
            state.holdsConcealment = true;
        }
        boolean hasConcealmentToStayHidden = stealth.hasConcealmentToStayHidden(player);
        if (state.stealthed && !hasConcealmentToStayHidden) {
            breakStealth(player);
        } else if (!state.stealthed && hasConcealmentToStayHidden) {
            enterStealth(player, state);
        }
    }

    private static int concealmentLostToBeingSeenOrInBrightLightThisDetection(ServerPlayer player) {
        int smallerHalf = CONCEALMENT_LOST_PER_TWO_DETECTIONS_WHILE_SEEN_OR_IN_BRIGHT_LIGHT / 2;
        boolean evenDetection = player.tickCount / DETECTION_INTERVAL_TICKS % 2 == 0;
        return evenDetection ? smallerHalf : CONCEALMENT_LOST_PER_TWO_DETECTIONS_WHILE_SEEN_OR_IN_BRIGHT_LIGHT - smallerHalf;
    }

    private static boolean isInBrightLight(ServerPlayer player, int brightestLightThatStillConceals) {
        return player.level().getMaxLocalRawBrightness(player.blockPosition()) > brightestLightThatStillConceals;
    }

    private static int concealmentLostToPosture(ServerPlayer player, boolean crouching) {
        if (crouching) {
            return 0;
        }
        return player.isSprinting()
                ? CONCEALMENT_LOST_PER_DETECTION_WHILE_SPRINTING
                : CONCEALMENT_LOST_PER_DETECTION_WHILE_STANDING;
    }

    private static void stopConcealing(ServerPlayer player, StealthState state) {
        if (state == null) {
            return;
        }
        if (state.stealthed) {
            breakStealth(player);
        } else {
            clearConcealment(player, state);
        }
    }

    private static void clearConcealment(ServerPlayer player, StealthState state) {
        if (state.holdsConcealment) {
            state.holdsConcealment = false;
            AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), 0);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getNewAboutToBeSetTarget() instanceof ServerPlayer player) {
            rememberMobThatMayBeTargeting(player, mob);
        }
    }

    public static List<Mob> mobsTargeting(ServerPlayer player) {
        Set<Mob> candidates = MOBS_THAT_MAY_BE_TARGETING_PLAYER.get(player.getUUID());
        if (candidates == null) {
            return List.of();
        }
        candidates.removeIf(mob -> !mob.isAlive() || mob.level() != player.level() || mob.getTarget() != player);
        return List.copyOf(candidates);
    }

    private static void rememberMobThatMayBeTargeting(ServerPlayer player, Mob mob) {
        if (AbilityAPI.getPassiveLevel(player, ClassAbilities.STEALTH.get()) > 0) {
            MOBS_THAT_MAY_BE_TARGETING_PLAYER
                    .computeIfAbsent(player.getUUID(), uuid -> Collections.newSetFromMap(new WeakHashMap<>()))
                    .add(mob);
        }
    }

    private static boolean isWatchedByMobTargetingThem(ServerPlayer player) {
        return mobsTargeting(player).stream()
                .anyMatch(mob -> !mob.hasEffect(MobEffects.BLINDNESS) && hasFreshLineOfSight(mob, player));
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer victim && !drainsConcealment(event.getSource())) {
            breakStealth(victim);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            if (event.getEntity() instanceof Mob victimMob) {
                rememberMobThatMayBeTargeting(attacker, victimMob);
            }
            StealthState attackerState = STATES.get(attacker.getUUID());
            if (attackerState != null && attackerState.stealthed
                    && isDirectMelee(event.getSource(), attacker) && isBehind(event.getEntity(), attacker)) {
                double backstabMultiplier = 1.0 + attacker.getAttributeValue(ClassAttributes.STEALTH_BACKSTAB_DAMAGE)
                        * ClassAbilities.STEALTH.get().backstabBonusScaleRisingFromOneAtThreshold(attacker);
                event.setAmount((float) (event.getAmount() * backstabMultiplier));
            }
            breakStealth(attacker);
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer victim && drainsConcealment(event.getSource())) {
            drainConcealment(victim, Mth.ceil(event.getNewDamage() * CONCEALMENT_LOST_PER_POINT_OF_ENVIRONMENTAL_DAMAGE));
        }
    }

    private static boolean drainsConcealment(DamageSource source) {
        return ENVIRONMENTAL_DAMAGE_THAT_DRAINS_CONCEALMENT.stream().anyMatch(source::is);
    }

    private static void drainConcealment(ServerPlayer player, int concealmentLost) {
        StealthState state = STATES.get(player.getUUID());
        if (state == null || !state.holdsConcealment || concealmentLost <= 0) {
            return;
        }
        StealthAbility stealth = ClassAbilities.STEALTH.get();
        AbilityAPI.addResourceValue(player, stealth, -concealmentLost);
        state.holdsConcealment = AbilityAPI.getResourceValue(player, stealth) > 0;
        if (state.stealthed && !stealth.hasConcealmentToStayHidden(player)) {
            breakStealth(player);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            breakStealth(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            breakStealth(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            breakStealth(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            breakStealth(player);
            STATES.remove(player.getUUID());
            MOBS_THAT_MAY_BE_TARGETING_PLAYER.remove(player.getUUID());
        }
    }

    private static boolean isLockedOut(ServerPlayer player, StealthState state) {
        return player.server.getTickCount() - state.lockoutStartTick < STEALTH_LOCKOUT_TICKS;
    }

    public static void reenterStealthWithConcealmentAtLeast(ServerPlayer player, int concealmentFloor) {
        StealthAbility stealth = ClassAbilities.STEALTH.get();
        int level = AbilityAPI.getPassiveLevel(player, stealth);
        if (level == 0) {
            return;
        }
        StealthState state = STATES.computeIfAbsent(player.getUUID(), uuid -> new StealthState());
        state.lockoutStartTick = NO_LOCKOUT_START_TICK;
        if (AbilityAPI.getResourceValue(player, stealth) < concealmentFloor) {
            AbilityAPI.setResourceValue(player, stealth, concealmentFloor);
        }
        enterStealth(player, state);
    }

    private static void enterStealth(ServerPlayer player, StealthState state) {
        state.stealthed = true;
        state.holdsConcealment = true;
        refreshStealthEffect(player, state);
        player.playNotifySound(SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS,
                STEALTH_ENTERED_SOUND_VOLUME, STEALTH_ENTERED_SOUND_PITCH);
    }

    public static void breakStealth(ServerPlayer player) {
        StealthState state = STATES.computeIfAbsent(player.getUUID(), uuid -> new StealthState());
        state.lockoutStartTick = player.server.getTickCount();
        clearConcealment(player, state);
        if (!state.stealthed) {
            return;
        }
        state.stealthed = false;
        MobEffectInstance current = player.getEffect(stealthEffect());
        if (state.appliedStealthEffect && current != null && current.getDuration() <= STEALTH_EFFECT_DURATION_TICKS) {
            player.removeEffect(stealthEffect());
        }
        state.appliedStealthEffect = false;
        player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS,
                STEALTH_BROKEN_SOUND_VOLUME, STEALTH_BROKEN_SOUND_PITCH);
    }

    private static void refreshStealthEffect(ServerPlayer player, StealthState state) {
        MobEffectInstance current = player.getEffect(stealthEffect());
        boolean ownEffectRunningOut = state.appliedStealthEffect && current != null
                && current.getDuration() < STEALTH_EFFECT_REFRESH_BELOW_TICKS;
        if (current == null || ownEffectRunningOut) {
            player.addEffect(new MobEffectInstance(stealthEffect(), STEALTH_EFFECT_DURATION_TICKS, 0, false, false, true));
            state.appliedStealthEffect = true;
        }
    }

    private static Holder<MobEffect> stealthEffect() {
        if (stealthEffect == null) {
            Optional<Holder.Reference<MobEffect>> relicsVanishing = BuiltInRegistries.MOB_EFFECT.getHolder(RELICS_VANISHING_ID);
            if (relicsVanishing.isPresent()) {
                stealthEffect = relicsVanishing.get();
            } else {
                LOGGER.warn("Stealth could not find mob effect {}; falling back to minecraft:invisibility", RELICS_VANISHING_ID);
                stealthEffect = MobEffects.INVISIBILITY;
            }
        }
        return stealthEffect;
    }

    private static boolean isDetectedByNearbyEnemy(ServerPlayer player, int detectionRadius) {
        double radiusSquared = (double) detectionRadius * detectionRadius;
        List<Mob> firstEnemyThatSeesPlayer = new ArrayList<>(1);
        player.level().getEntities(EntityTypeTest.forClass(Mob.class), player.getBoundingBox().inflate(detectionRadius),
                mob -> mob instanceof Enemy && mob.isAlive()
                        && !mob.hasEffect(MobEffects.BLINDNESS)
                        && mob.distanceToSqr(player) <= radiusSquared
                        && isFacing(mob, player)
                        && hasFreshLineOfSight(mob, player),
                firstEnemyThatSeesPlayer, 1);
        return !firstEnemyThatSeesPlayer.isEmpty();
    }

    private static boolean hasFreshLineOfSight(Mob mob, ServerPlayer player) {
        return mob.isNoAi() ? mob.hasLineOfSight(player) : mob.getSensing().hasLineOfSight(player);
    }

    private static boolean isFacing(Mob mob, ServerPlayer player) {
        Vec3 mobToPlayer = player.getEyePosition().subtract(mob.getEyePosition()).normalize();
        return mob.getViewVector(1.0f).dot(mobToPlayer) > DETECTION_FACING_DOT_THRESHOLD;
    }

    private static boolean isDirectMelee(DamageSource source, ServerPlayer attacker) {
        return source.getDirectEntity() == attacker
                && source.is(DamageTypes.PLAYER_ATTACK);
    }

    public static boolean isBehind(LivingEntity target, ServerPlayer attacker) {
        return isBehind(target, attacker, BACKSTAB_BEHIND_DOT_THRESHOLD);
    }

    public static boolean isBehind(LivingEntity target, ServerPlayer attacker, double behindDotThreshold) {
        Vec3 targetLook = target.getViewVector(1.0f).multiply(1.0, 0.0, 1.0).normalize();
        Vec3 targetToAttacker = attacker.position().subtract(target.position()).multiply(1.0, 0.0, 1.0).normalize();
        return targetLook.dot(targetToAttacker) < behindDotThreshold;
    }
}
