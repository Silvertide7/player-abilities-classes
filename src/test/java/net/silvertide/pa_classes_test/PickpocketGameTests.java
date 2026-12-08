package net.silvertide.pa_classes_test;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.silvertide.pa_classes.ability.PickpocketAbility;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;

import java.util.Objects;

import static net.silvertide.pa_classes_test.TestPlayers.TEST_GRANT_SOURCE;
import static net.silvertide.pa_classes_test.TestPlayers.connectedPlayer;
import static net.silvertide.pa_classes_test.TestPlayers.logOut;

@GameTestHolder(PAClassesTest.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PickpocketGameTests {
    private static final String EMPTY_TEMPLATE = "empty";
    private static final int LEVEL = 2;
    private static final int FULL_CONCEALMENT = 100;
    private static final int LEVEL_TWO_CAST_TICKS = 20;
    private static final int LEVEL_ONE_CAST_TICKS = 40;
    private static final int LIFT_ATTEMPTS = 20;
    private static final int FEWEST_IRON_A_GOLEM_DROPS = 3;
    private static final float FACING_SOUTH_DEGREES = 0.0f;
    private static final float FACING_NORTH_DEGREES = 180.0f;
    private static final Vec3 MARK_POS = new Vec3(2.5, 1.0, 2.5);
    private static final Vec3 BEHIND_MARK = new Vec3(2.5, 1.0, 1.0);
    private static final Vec3 IN_FRONT_OF_MARK = new Vec3(2.5, 1.0, 4.0);
    private static final Vec3 JUST_BEHIND_THE_MARKS_SHOULDER = new Vec3(4.3, 1.0, 2.0);
    private static final float CHANCE_TOLERANCE = 1.0e-6f;

    private PickpocketGameTests() {
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void anAttemptFromBehindUsesUpTheMobWhetherCaughtOrNot(GameTestHelper helper) {
        IronGolem golem = facingSouth(helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, MARK_POS));
        ServerPlayer player = thiefAt(helper, BEHIND_MARK, FACING_SOUTH_DEGREES);
        helper.assertTrue(AbilityAPI.use(player, ClassAbilities.PICKPOCKET.get()), "pickpocket from behind was refused");
        for (int tick = 0; tick < LEVEL_TWO_CAST_TICKS; tick++) {
            AbilityAPI.serverTick(player);
        }
        helper.assertTrue(PickpocketAbility.isPickpocketed(golem), "golem was not marked as pickpocketed");
        helper.assertTrue(AbilityAPI.getResourceValue(player, ClassAbilities.STEALTH.get()) < FULL_CONCEALMENT,
                "pickpocket spent no concealment");
        golem.setTarget(null);
        AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), FULL_CONCEALMENT);
        helper.assertFalse(ClassAbilities.PICKPOCKET.get().canUse(player, LEVEL), "the same golem was pickpocketed twice");
        assertRefusedWith(helper, player, "message.pa_classes.pickpocket_nothing_to_take");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void levelOneLiftsOneOrTwoSingleItems(GameTestHelper helper) {
        ServerPlayer player = thiefAt(helper, BEHIND_MARK, FACING_SOUTH_DEGREES, 1);
        player.setGameMode(GameType.CREATIVE);
        int successfulLifts = 0;
        for (int attempt = 0; attempt < LIFT_ATTEMPTS; attempt++) {
            IronGolem golem = facingSouth(helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, MARK_POS));
            player.getInventory().clearContent();
            AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), FULL_CONCEALMENT);
            helper.assertTrue(AbilityAPI.use(player, ClassAbilities.PICKPOCKET.get()), "level 1 pickpocket was refused");
            for (int tick = 0; tick < LEVEL_ONE_CAST_TICKS; tick++) {
                AbilityAPI.serverTick(player);
            }
            boolean caught = AbilityAPI.getResourceValue(player, ClassAbilities.STEALTH.get()) == 0;
            int itemsLifted = player.getInventory().items.stream().mapToInt(ItemStack::getCount).sum();
            if (!caught) {
                successfulLifts++;
                helper.assertTrue(itemsLifted >= 1 && itemsLifted <= 2,
                        "level 1 lifted " + itemsLifted + " items, expected 1 or 2");
            }
            golem.discard();
        }
        helper.assertTrue(successfulLifts > 0, "no level 1 lift succeeded in " + LIFT_ATTEMPTS + " tries");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void aHaulThatOnlyPartlyFitsDropsTheRest(GameTestHelper helper) {
        ServerPlayer player = thiefAt(helper, BEHIND_MARK, FACING_SOUTH_DEGREES);
        player.setGameMode(GameType.CREATIVE);
        for (int attempt = 0; attempt < LIFT_ATTEMPTS; attempt++) {
            IronGolem golem = facingSouth(helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, MARK_POS));
            fillInventoryLeavingOneIronIngotOfRoom(player);
            AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), FULL_CONCEALMENT);
            helper.assertTrue(AbilityAPI.use(player, ClassAbilities.PICKPOCKET.get()), "pickpocket was refused");
            for (int tick = 0; tick < LEVEL_TWO_CAST_TICKS; tick++) {
                AbilityAPI.serverTick(player);
            }
            golem.discard();
            if (AbilityAPI.getResourceValue(player, ClassAbilities.STEALTH.get()) > 0) {
                int ironInInventory = player.getInventory().countItem(Items.IRON_INGOT);
                int ironDropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4.0))
                        .stream().filter(drop -> drop.getItem().is(Items.IRON_INGOT))
                        .mapToInt(drop -> drop.getItem().getCount()).sum();
                helper.assertValueEqual(ironInInventory, Items.IRON_INGOT.getDefaultMaxStackSize(), "iron in inventory");
                helper.assertTrue(ironDropped >= FEWEST_IRON_A_GOLEM_DROPS - 1,
                        "only " + ironDropped + " iron dropped beside a full inventory");
                logOut(helper, player);
                helper.succeed();
                return;
            }
        }
        helper.fail("no pickpocket succeeded in " + LIFT_ATTEMPTS + " tries");
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void cannotPickpocketFromTheFront(GameTestHelper helper) {
        zombieFacingSouth(helper);
        ServerPlayer player = thiefAt(helper, IN_FRONT_OF_MARK, FACING_NORTH_DEGREES);
        helper.assertFalse(ClassAbilities.PICKPOCKET.get().canUse(player, LEVEL), "pickpocket from the front was allowed");
        assertRefusedWith(helper, player, "message.pa_classes.pickpocket_not_behind");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void justBehindTheShoulderCountsAsBehind(GameTestHelper helper) {
        Zombie zombie = zombieFacingSouth(helper);
        ServerPlayer player = thiefAt(helper, JUST_BEHIND_THE_MARKS_SHOULDER, FACING_SOUTH_DEGREES);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, zombie.getBoundingBox().getCenter());
        ClassAbilities.PICKPOCKET.get().canUse(player, LEVEL);
        helper.assertFalse("message.pa_classes.pickpocket_not_behind".equals(AbilityAPI.getUseData(player)),
                "just behind the shoulder did not count as behind");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void aMobWithNothingToDropIsUsedUpForFree(GameTestHelper helper) {
        Villager villager = facingSouth(helper.spawnWithNoFreeWill(EntityType.VILLAGER, MARK_POS));
        ServerPlayer player = thiefAt(helper, BEHIND_MARK, FACING_SOUTH_DEGREES);
        helper.assertFalse(AbilityAPI.use(player, ClassAbilities.PICKPOCKET.get()), "pickpocket on a villager started");
        assertRefusedWith(helper, player, "message.pa_classes.pickpocket_empty");
        helper.assertTrue(PickpocketAbility.isPickpocketed(villager), "empty-pocketed villager was not marked");
        helper.assertValueEqual(AbilityAPI.getResourceValue(player, ClassAbilities.STEALTH.get()), FULL_CONCEALMENT,
                "concealment spent on empty pockets");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void babyAnimalsHaveNothingToTake(GameTestHelper helper) {
        Cow calf = facingSouth(helper.spawnWithNoFreeWill(EntityType.COW, MARK_POS));
        calf.setBaby(true);
        ServerPlayer player = thiefAt(helper, BEHIND_MARK, FACING_SOUTH_DEGREES);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, calf.getBoundingBox().getCenter());
        helper.assertFalse(ClassAbilities.PICKPOCKET.get().canUse(player, LEVEL), "a calf was pickpocketable");
        assertRefusedWith(helper, player, "message.pa_classes.pickpocket_nothing_to_take");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void theMarkSurvivesConversion(GameTestHelper helper) {
        Zombie zombie = zombieFacingSouth(helper);
        PickpocketAbility.markPickpocketed(zombie);
        Drowned drowned = Objects.requireNonNull(zombie.convertTo(EntityType.DROWNED, true), "zombie did not convert");
        EventHooks.onLivingConvert(zombie, drowned);
        helper.assertTrue(PickpocketAbility.isPickpocketed(drowned), "the drowned lost the pickpocket mark");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void successChanceRisesWithConcealmentToNinetyPercentAtLevelTwo(GameTestHelper helper) {
        assertChance(helper, 1, 50, 0.35f);
        assertChance(helper, 1, 100, 0.7f);
        assertChance(helper, 2, 50, 0.5f);
        assertChance(helper, 2, 75, 0.7f);
        assertChance(helper, 2, 100, 0.9f);
        helper.succeed();
    }

    private static void assertChance(GameTestHelper helper, int level, int concealment, float expected) {
        float chance = PickpocketAbility.successChance(level, concealment);
        helper.assertTrue(Math.abs(chance - expected) < CHANCE_TOLERANCE,
                "level " + level + " at " + concealment + " concealment gave " + chance + ", expected " + expected);
    }

    private static Zombie zombieFacingSouth(GameTestHelper helper) {
        return facingSouth(helper.spawnWithNoFreeWill(EntityType.ZOMBIE, MARK_POS));
    }

    private static <T extends Mob> T facingSouth(T mob) {
        mob.setYRot(FACING_SOUTH_DEGREES);
        mob.setYHeadRot(FACING_SOUTH_DEGREES);
        mob.setYBodyRot(FACING_SOUTH_DEGREES);
        return mob;
    }

    private static void assertRefusedWith(GameTestHelper helper, ServerPlayer player, String expectedReasonKey) {
        Object refusalReason = AbilityAPI.getUseData(player);
        helper.assertTrue(expectedReasonKey.equals(refusalReason),
                "refusal reason was " + refusalReason + ", expected " + expectedReasonKey);
    }

    private static void fillInventoryLeavingOneIronIngotOfRoom(ServerPlayer player) {
        player.getInventory().clearContent();
        player.getInventory().items.replaceAll(empty -> new ItemStack(Items.DIRT, Items.DIRT.getDefaultMaxStackSize()));
        player.getInventory().items.set(0, new ItemStack(Items.IRON_INGOT, Items.IRON_INGOT.getDefaultMaxStackSize() - 1));
    }

    private static ServerPlayer thiefAt(GameTestHelper helper, Vec3 relativePos, float facingDegrees) {
        return thiefAt(helper, relativePos, facingDegrees, LEVEL);
    }

    private static ServerPlayer thiefAt(GameTestHelper helper, Vec3 relativePos, float facingDegrees, int level) {
        ServerPlayer player = connectedPlayer(helper, "pickpocket-test");
        Vec3 absolutePos = helper.absoluteVec(relativePos);
        player.moveTo(absolutePos.x, absolutePos.y, absolutePos.z, facingDegrees, 0.0f);
        player.setYHeadRot(facingDegrees);
        AbilityAPI.grant(player, TEST_GRANT_SOURCE, ClassAbilities.STEALTH.get(), level);
        AbilityAPI.grant(player, TEST_GRANT_SOURCE, ClassAbilities.PICKPOCKET.get(), level);
        AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), FULL_CONCEALMENT);
        return player;
    }
}
