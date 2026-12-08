package net.silvertide.pa_classes.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.silvertide.pa_classes.PAClasses;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = PAClasses.MOD_ID)
public final class SmokeBombEventHandlers {
    private static final Map<UUID, Map<Mob, Long>> RETARGET_BLOCKED_UNTIL_TICK_BY_PLAYER = new HashMap<>();

    private SmokeBombEventHandlers() {
    }

    public static void blockRetargeting(ServerPlayer player, Mob mob, int ticks) {
        RETARGET_BLOCKED_UNTIL_TICK_BY_PLAYER.computeIfAbsent(player.getUUID(), uuid -> new WeakHashMap<>())
                .put(mob, (long) player.server.getTickCount() + ticks);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getNewAboutToBeSetTarget() instanceof ServerPlayer player
                && isRetargetBlocked(mob, player)) {
            event.setCanceled(true);
        }
    }

    private static boolean isRetargetBlocked(Mob mob, ServerPlayer player) {
        Map<Mob, Long> blockedUntilTick = RETARGET_BLOCKED_UNTIL_TICK_BY_PLAYER.get(player.getUUID());
        Long untilTick = blockedUntilTick == null ? null : blockedUntilTick.get(mob);
        return untilTick != null && player.server.getTickCount() < untilTick;
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && event.getEntity() instanceof Mob mob) {
            Map<Mob, Long> blockedUntilTick = RETARGET_BLOCKED_UNTIL_TICK_BY_PLAYER.get(attacker.getUUID());
            if (blockedUntilTick != null) {
                blockedUntilTick.remove(mob);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        RETARGET_BLOCKED_UNTIL_TICK_BY_PLAYER.remove(event.getEntity().getUUID());
    }
}
