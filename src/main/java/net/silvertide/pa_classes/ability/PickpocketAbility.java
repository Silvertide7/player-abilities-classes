package net.silvertide.pa_classes.ability;

import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.event.StealthEventHandlers;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;
import net.silvertide.player_abilities.api.AbilityResourceAmount;
import net.silvertide.player_abilities.api.AbilityResourceCost;
import net.silvertide.player_abilities.api.AbilityUseType;
import net.silvertide.player_abilities.api.ActiveAbility;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class PickpocketAbility extends ActiveAbility {
    private static final TagKey<EntityType<?>> PICKPOCKET_IMMUNE =
            TagKey.create(Registries.ENTITY_TYPE, PAClasses.id("pickpocket_immune"));
    private static final String PICKPOCKETED_TAG = PAClasses.id("pickpocketed").toString();
    private static final int COOLDOWN_TICKS = 600;
    private static final double ANYWHERE_PAST_THE_SHOULDERS_DOT_THRESHOLD = 0.0;
    private static final int CONCEALMENT_WHERE_SUCCESS_CHANCE_STARTS_RISING = 50;
    private static final int CONCEALMENT_WHERE_SUCCESS_CHANCE_PEAKS = 100;
    private static final float EXTRA_HAUL_CHANCE_WITHOUT_LUCK = 0.25f;
    private static final float EXTRA_HAUL_CHANCE_PER_LUCK = 0.15f;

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
        return byLevel(level, 40, 20);
    }

    @Override
    public int getCooldownTicks(int level) {
        return COOLDOWN_TICKS;
    }

    @Override
    public Optional<AbilityResourceCost> getResourceCost(int level) {
        return Optional.of(new AbilityResourceCost(ClassAbilities.STEALTH.get(),
                AbilityResourceAmount.flat(byLevel(level, 60, 50)),
                AbilityResourceAmount.flat(byLevel(level, 60, 40))));
    }

    @Override
    public boolean canUse(ServerPlayer player, int level) {
        if (AbilityAPI.getUseData(player) instanceof PickpocketMark mark) {
            return stillPickpocketable(player, mark);
        }
        Mob target = mobInReach(player);
        String failureKey = whyCannotPickpocket(player, target);
        if (failureKey != null) {
            AbilityAPI.setUseData(player, failureKey);
            return false;
        }
        List<ItemStack> haul = haul(player, target, level);
        if (haul.isEmpty()) {
            markPickpocketed(target);
            AbilityAPI.setUseData(player, "message.pa_classes.pickpocket_empty");
            return false;
        }
        AbilityAPI.setUseData(player, new PickpocketMark(target, haul));
        return true;
    }

    @Override
    public Component getUseFailureMessage(ServerPlayer player, int level) {
        return AbilityAPI.getUseData(player) instanceof String failureKey
                ? Component.translatable(failureKey)
                : Component.translatable("message.pa_classes.pickpocket_no_target");
    }

    @Override
    public void onUseReleased(ServerPlayer player, int level) {
        if (!(AbilityAPI.getUseData(player) instanceof PickpocketMark(Mob target, List<ItemStack> haul))) {
            return;
        }
        markPickpocketed(target);
        int concealment = AbilityAPI.getResourceValue(player, ClassAbilities.STEALTH.get());
        if (player.getRandom().nextFloat() < successChance(level, concealment)) {
            pocket(player, haul);
        } else {
            getCaught(player, target);
        }
    }

    public static float successChance(int level, int concealment) {
        float concealmentProgress = Mth.clamp(
                (float) (concealment - CONCEALMENT_WHERE_SUCCESS_CHANCE_STARTS_RISING)
                        / (CONCEALMENT_WHERE_SUCCESS_CHANCE_PEAKS - CONCEALMENT_WHERE_SUCCESS_CHANCE_STARTS_RISING),
                0.0f, 1.0f);
        return Mth.lerp(concealmentProgress, byLevel(level, 0.35f, 0.5f), byLevel(level, 0.7f, 0.9f));
    }

    private static Mob mobInReach(ServerPlayer player) {
        Vec3 eyePosition = player.getEyePosition();
        Vec3 reachEnd = eyePosition.add(player.getViewVector(1.0f).scale(player.entityInteractionRange()));
        Vec3 blockHit = player.level().clip(new ClipContext(eyePosition, reachEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        AABB searchBox = player.getBoundingBox().expandTowards(blockHit.subtract(eyePosition)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eyePosition, blockHit, searchBox,
                entity -> entity instanceof Mob && entity.isAlive(), eyePosition.distanceToSqr(blockHit));
        return hit != null && hit.getEntity() instanceof Mob mob ? mob : null;
    }

    private static boolean stillPickpocketable(ServerPlayer player, PickpocketMark mark) {
        String failureKey = whyCannotPickpocket(player, mark.target());
        AbilityAPI.setUseData(player, failureKey != null ? failureKey : mark);
        return failureKey == null;
    }

    private static String whyCannotPickpocket(ServerPlayer player, Mob target) {
        if (target == null || !target.isAlive() || !player.canInteractWithEntity(target, 1.0)) {
            return "message.pa_classes.pickpocket_no_target";
        }
        if (target instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null
                && !ownable.getOwnerUUID().equals(player.getUUID())) {
            return "message.pa_classes.pickpocket_owned";
        }
        if (target.getType().is(PICKPOCKET_IMMUNE)
                || !dropsDeathLoot(target)
                || lootTable(player, target) == LootTable.EMPTY
                || isPickpocketed(target)) {
            return "message.pa_classes.pickpocket_nothing_to_take";
        }
        if (target.getTarget() == player || !StealthEventHandlers.isBehind(target, player, ANYWHERE_PAST_THE_SHOULDERS_DOT_THRESHOLD)) {
            return "message.pa_classes.pickpocket_not_behind";
        }
        return null;
    }

    private static boolean dropsDeathLoot(Mob target) {
        return (target instanceof Monster || !target.isBaby())
                && target.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT);
    }

    public static boolean isPickpocketed(LivingEntity entity) {
        return entity.getPersistentData().getBoolean(PICKPOCKETED_TAG);
    }

    public static void markPickpocketed(LivingEntity entity) {
        entity.getPersistentData().putBoolean(PICKPOCKETED_TAG, true);
    }

    private static void pocket(ServerPlayer player, List<ItemStack> haul) {
        Component haulDescription = ComponentUtils.formatList(haul,
                stack -> Component.translatable("message.pa_classes.pickpocket_haul_entry",
                        stack.getCount(), stack.getHoverName()));
        haul.forEach(player.getInventory()::placeItemBackInInventory);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.4f);
        player.displayClientMessage(Component.translatable("message.pa_classes.pickpocket_success", haulDescription), true);
    }

    private static List<ItemStack> haul(ServerPlayer player, Mob target, int level) {
        boolean landsExtraHaul = player.getRandom().nextFloat()
                < EXTRA_HAUL_CHANCE_WITHOUT_LUCK + EXTRA_HAUL_CHANCE_PER_LUCK * player.getLuck();
        List<ItemStack> roll = roll(player, target, level);
        if (level >= 2) {
            if (landsExtraHaul) {
                roll.addAll(roll(player, target, level));
            }
            return roll;
        }
        if (roll.isEmpty()) {
            return roll;
        }
        List<ItemStack> kept = new ArrayList<>(List.of(roll.getFirst().copyWithCount(1)));
        if (landsExtraHaul) {
            secondSingleItem(player, target, level, roll).ifPresent(second -> addMerged(kept, second));
        }
        return kept;
    }

    private static Optional<ItemStack> secondSingleItem(ServerPlayer player, Mob target, int level, List<ItemStack> roll) {
        if (roll.size() > 1) {
            return Optional.of(roll.get(1).copyWithCount(1));
        }
        if (roll.getFirst().getCount() > 1) {
            return Optional.of(roll.getFirst().copyWithCount(1));
        }
        return roll(player, target, level).stream().findFirst().map(stack -> stack.copyWithCount(1));
    }

    private static void addMerged(List<ItemStack> kept, ItemStack item) {
        kept.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, item)).findFirst()
                .ifPresentOrElse(stack -> stack.grow(item.getCount()), () -> kept.add(item));
    }

    private static List<ItemStack> roll(ServerPlayer player, Mob target, int level) {
        List<ItemStack> items = new ArrayList<>(lootTable(player, target).getRandomItems(lootParams(player, target, level)));
        items.removeIf(ItemStack::isEmpty);
        Util.shuffle(items, player.getRandom());
        return items;
    }

    private static LootTable lootTable(ServerPlayer player, Mob target) {
        return player.serverLevel().getServer().reloadableRegistries().getLootTable(target.getLootTable());
    }

    private static LootParams lootParams(ServerPlayer player, Mob target, int level) {
        ServerLevel serverLevel = player.serverLevel();
        LootParams.Builder builder = new LootParams.Builder(serverLevel)
                .withParameter(LootContextParams.THIS_ENTITY, target)
                .withParameter(LootContextParams.ORIGIN, target.position())
                .withLuck(player.getLuck());
        if (level >= 2) {
            builder.withParameter(LootContextParams.DAMAGE_SOURCE, serverLevel.damageSources().playerAttack(player))
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player);
        } else {
            builder.withParameter(LootContextParams.DAMAGE_SOURCE, serverLevel.damageSources().generic());
        }
        return builder.create(LootContextParamSets.ENTITY);
    }

    private static void getCaught(ServerPlayer player, Mob target) {
        StealthEventHandlers.breakStealth(player);
        AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), 0);
        if (target instanceof NeutralMob neutralMob) {
            neutralMob.setPersistentAngerTarget(player.getUUID());
            neutralMob.startPersistentAngerTimer();
        }
        if (target instanceof Enemy || target instanceof NeutralMob) {
            target.setTarget(player);
            if (target.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
                target.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
            }
        }
        target.playAmbientSound();
        player.displayClientMessage(Component.translatable("message.pa_classes.pickpocket_caught"), true);
    }

    private record PickpocketMark(Mob target, List<ItemStack> haul) {
    }
}
