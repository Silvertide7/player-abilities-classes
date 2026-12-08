package net.silvertide.pa_classes_test;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.silvertide.pa_classes.ability.SmokeBombAbility;
import net.silvertide.pa_classes.event.StealthEventHandlers;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.player_abilities.api.AbilityAPI;

import static net.silvertide.pa_classes_test.TestPlayers.TEST_GRANT_SOURCE;
import static net.silvertide.pa_classes_test.TestPlayers.connectedPlayer;
import static net.silvertide.pa_classes_test.TestPlayers.logOut;

@GameTestHolder(PAClassesTest.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmokeBombGameTests {
    private static final String EMPTY_TEMPLATE = "empty";
    private static final int STEALTH_LEVEL_THAT_HIDES_IN_ANY_LIGHT = 2;
    private static final Vec3 PLAYER_POS = new Vec3(1.5, 1.0, 1.5);
    private static final Vec3 CLOSE_MOB_POS = new Vec3(3.5, 1.0, 1.5);
    private static final Vec3 SECOND_CLOSE_MOB_POS = new Vec3(1.5, 1.0, 4.5);
    private static final Vec3 FAR_BEYOND_BLIND_RADIUS_POS = new Vec3(30.5, 1.0, 1.5);
    private static final int WALL_X = 2;
    private static final float FACING_AWAY_FROM_PLAYER_YAW = 0.0f;
    private static final int CONCEALMENT_ABOVE_FLOOR = 90;
    private static final int GATHERED_CONCEALMENT = 40;
    private static final float NUDGE_DAMAGE = 0.5f;
    private static final int BLINDNESS_TICKS = 100;
    private static final int AI_TICKS_TO_ACT = 4;

    private SmokeBombGameTests() {
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void bombDropsEveryTargeterAtAnyRangeAndBlindsOnlyCloseMobs(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 1);
        Zombie revengefulZombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CLOSE_MOB_POS);
        revengefulZombie.setTarget(player);
        revengefulZombie.setLastHurtByMob(player);
        Piglin piglin = helper.spawnWithNoFreeWill(EntityType.PIGLIN, SECOND_CLOSE_MOB_POS);
        piglin.hurt(player.damageSources().playerAttack(player), NUDGE_DAMAGE);
        piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
        Zombie farZombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, FAR_BEYOND_BLIND_RADIUS_POS);
        farZombie.setTarget(player);
        helper.assertTrue(piglin.getTarget() == player, "piglin brain target was not set up");

        smokeBomb(helper, player, 1);

        helper.assertTrue(revengefulZombie.getTarget() == null, "close zombie kept its target");
        helper.assertTrue(revengefulZombie.getLastHurtByMob() == null, "close zombie kept its revenge target");
        helper.assertTrue(piglin.getTarget() == null, "piglin kept its brain target");
        helper.assertTrue(farZombie.getTarget() == null, "zombie 29 blocks away kept its target");
        helper.assertTrue(revengefulZombie.hasEffect(MobEffects.BLINDNESS), "close zombie was not blinded");
        helper.assertTrue(piglin.hasEffect(MobEffects.BLINDNESS), "close piglin was not blinded");
        helper.assertFalse(farZombie.hasEffect(MobEffects.BLINDNESS), "zombie beyond 9 blocks was blinded");
        farZombie.discard();
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void bossesInImmuneTagKeepTargetAndSight(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 1);
        Mob wither = helper.spawnWithNoFreeWill(EntityType.WITHER, CLOSE_MOB_POS);
        wither.setTarget(player);
        helper.assertTrue(EntityType.WITHER.is(SmokeBombAbility.SMOKE_BOMB_IMMUNE), "wither missing from immune tag");

        smokeBomb(helper, player, 1);

        helper.assertTrue(wither.getTarget() == player, "boss lost its target");
        helper.assertFalse(wither.hasEffect(MobEffects.BLINDNESS), "boss was blinded");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void bombBypassesLockoutAndFloorsConcealmentByLevel(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 1);
        player.setPose(Pose.CROUCHING);
        StealthEventHandlers.onPlayerChangedDimension(
                new PlayerEvent.PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER));
        tickStealth(player);
        helper.assertValueEqual(concealment(player), 0, "concealment gathered during the lockout");

        smokeBomb(helper, player, 1);

        int levelOneFloor = SmokeBombAbility.concealmentAfterBomb(1);
        helper.assertValueEqual(concealment(player), levelOneFloor, "concealment after level 1 bomb");
        helper.assertTrue(player.hasEffect(MobEffects.INVISIBILITY), "player not hidden after bomb");
        tickStealth(player);
        helper.assertValueEqual(concealment(player), levelOneFloor + 1,
                "crouching after the bomb should keep gathering concealment");
        helper.assertTrue(player.hasEffect(MobEffects.INVISIBILITY), "stealth dropped on the first tick after bomb");

        AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), 0);
        smokeBomb(helper, player, 2);
        helper.assertValueEqual(concealment(player), SmokeBombAbility.concealmentAfterBomb(2),
                "concealment after level 2 bomb");

        AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), CONCEALMENT_ABOVE_FLOOR);
        smokeBomb(helper, player, 2);
        helper.assertValueEqual(concealment(player), CONCEALMENT_ABOVE_FLOOR, "bomb lowered higher concealment");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void blindedEnemyCannotDetectHiddenPlayer(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 1);
        player.setPose(Pose.CROUCHING);
        Zombie watcher = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CLOSE_MOB_POS);
        watcher.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        watcher.setYHeadRot(watcher.getYRot());

        smokeBomb(helper, player, 1);
        helper.assertTrue(watcher.hasEffect(MobEffects.BLINDNESS), "watcher was not blinded");
        tickStealth(player);
        int levelOneFloor = SmokeBombAbility.concealmentAfterBomb(1);
        helper.assertValueEqual(concealment(player), levelOneFloor + 1, "blinded watcher drained concealment");

        watcher.removeEffect(MobEffects.BLINDNESS);
        tickStealth(player);
        helper.assertTrue(concealment(player) < levelOneFloor,
                "watcher with sight should detect the player, concealment " + concealment(player));
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void targeterNeedsLineOfSightToStopConcealmentAndBlindnessVoidsIt(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 1);
        player.setPose(Pose.CROUCHING);
        AbilityAPI.setResourceValue(player, ClassAbilities.STEALTH.get(), GATHERED_CONCEALMENT - 1);
        tickStealth(player);
        helper.assertValueEqual(concealment(player), GATHERED_CONCEALMENT, "concealment gathered with nobody hunting");

        Zombie hunter = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CLOSE_MOB_POS);
        hunter.setYRot(FACING_AWAY_FROM_PLAYER_YAW);
        hunter.setYHeadRot(FACING_AWAY_FROM_PLAYER_YAW);
        hunter.setTarget(player);
        tickStealth(player);
        int concealmentBeforeWall = concealment(player);
        helper.assertTrue(concealmentBeforeWall < GATHERED_CONCEALMENT,
                "a targeting mob in sight should drain even facing away, concealment " + concealmentBeforeWall);

        setWall(helper, Blocks.STONE);
        helper.startSequence().thenIdle(1).thenExecute(() -> {
            tickStealth(player);
            helper.assertValueEqual(concealment(player), concealmentBeforeWall + 1,
                    "concealment should gather once the hunter loses sight");
            setWall(helper, Blocks.AIR);
            hunter.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS_TICKS));
        }).thenIdle(1).thenExecute(() -> {
            tickStealth(player);
            helper.assertValueEqual(concealment(player), concealmentBeforeWall + 2,
                    "a blinded hunter should not stop concealment");
            logOut(helper, player);
        }).thenSucceed();
    }

    private static void setWall(GameTestHelper helper, Block block) {
        for (int height = 1; height <= 3; height++) {
            helper.setBlock(new BlockPos(WALL_X, height, 1), block);
        }
    }

    @GameTest(template = EMPTY_TEMPLATE, timeoutTicks = 200)
    public static void levelTwoBlocksRetargetingUntilWindowEndsOrTheMobIsHit(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 2);
        Zombie confused = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CLOSE_MOB_POS);
        Zombie struck = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, SECOND_CLOSE_MOB_POS);
        confused.setTarget(player);
        struck.setTarget(player);

        smokeBomb(helper, player, 2);

        confused.setTarget(player);
        helper.assertTrue(confused.getTarget() == null, "retarget allowed inside the level 2 window");
        struck.hurt(player.damageSources().playerAttack(player), NUDGE_DAMAGE);
        struck.setTarget(player);
        helper.assertTrue(struck.getTarget() == player, "a mob the player hit should be free to retarget");

        helper.startSequence().thenIdle(SmokeBombAbility.RETARGET_BLOCKED_TICKS_AT_LEVEL_2).thenExecute(() -> {
            confused.setTarget(player);
            helper.assertTrue(confused.getTarget() == player, "retarget still blocked after the window");
            logOut(helper, player);
        }).thenSucceed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void levelOneDoesNotBlockRetargeting(GameTestHelper helper) {
        ServerPlayer player = hiddenCapablePlayer(helper, 1);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CLOSE_MOB_POS);
        zombie.setTarget(player);

        smokeBomb(helper, player, 1);
        helper.assertTrue(zombie.getTarget() == null, "zombie kept its target");
        zombie.setTarget(player);
        helper.assertTrue(zombie.getTarget() == player, "level 1 bomb blocked retargeting");
        logOut(helper, player);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE)
    public static void levelOneBombStopsRevengeGoalFromRestoringTarget(GameTestHelper helper) {
        assertRevengeGoalStaysStoppedAfterBomb(helper, 1, AI_TICKS_TO_ACT);
    }

    @GameTest(template = EMPTY_TEMPLATE, timeoutTicks = 200)
    public static void levelTwoBombLeavesNoRevengeTargetWhenWindowEnds(GameTestHelper helper) {
        assertRevengeGoalStaysStoppedAfterBomb(helper, 2,
                SmokeBombAbility.RETARGET_BLOCKED_TICKS_AT_LEVEL_2 + AI_TICKS_TO_ACT);
    }

    private static void assertRevengeGoalStaysStoppedAfterBomb(GameTestHelper helper, int level, int ticksAfterBomb) {
        ServerPlayer player = hiddenCapablePlayer(helper, level);
        Zombie avenger = helper.spawn(EntityType.ZOMBIE, CLOSE_MOB_POS);
        helper.startSequence().thenIdle(1).thenExecute(() ->
                avenger.hurt(player.damageSources().playerAttack(player), NUDGE_DAMAGE)
        ).thenIdle(AI_TICKS_TO_ACT).thenExecute(() -> {
            helper.assertTrue(avenger.getTarget() == player, "revenge goal never targeted the player");
            smokeBomb(helper, player, level);
        }).thenIdle(ticksAfterBomb).thenExecute(() -> {
            helper.assertTrue(avenger.getTarget() == null, "revenge goal restored the target after the bomb");
            logOut(helper, player);
        }).thenSucceed();
    }

    private static ServerPlayer hiddenCapablePlayer(GameTestHelper helper, int smokeBombLevel) {
        ServerPlayer player = connectedPlayer(helper, "smoke-bomb-test");
        Vec3 position = helper.absoluteVec(PLAYER_POS);
        player.moveTo(position.x, position.y, position.z, 0.0f, 0.0f);
        AbilityAPI.grant(player, TEST_GRANT_SOURCE, ClassAbilities.STEALTH.get(), STEALTH_LEVEL_THAT_HIDES_IN_ANY_LIGHT);
        AbilityAPI.grant(player, TEST_GRANT_SOURCE, ClassAbilities.SMOKE_BOMB.get(), smokeBombLevel);
        return player;
    }

    private static void smokeBomb(GameTestHelper helper, ServerPlayer player, int level) {
        SmokeBombAbility smokeBomb = ClassAbilities.SMOKE_BOMB.get();
        helper.assertTrue(smokeBomb.canUse(player, level), "Smoke Bomb refused a player with Stealth");
        smokeBomb.onUse(player, level);
    }

    private static void tickStealth(ServerPlayer player) {
        StealthEventHandlers.onPlayerTick(new PlayerTickEvent.Post(player));
    }

    private static int concealment(ServerPlayer player) {
        return AbilityAPI.getResourceValue(player, ClassAbilities.STEALTH.get());
    }
}
