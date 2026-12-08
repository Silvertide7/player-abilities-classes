package net.silvertide.pa_classes.registry;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.ability.PickpocketAbility;
import net.silvertide.pa_classes.ability.ShadowSightAbility;
import net.silvertide.pa_classes.ability.ShadowStepAbility;
import net.silvertide.pa_classes.ability.SmokeBombAbility;
import net.silvertide.pa_classes.ability.StealthAbility;
import net.silvertide.player_abilities.api.Ability;
import net.silvertide.player_abilities.api.AbilityRegistry;

public final class ClassAbilities {
    private static final DeferredRegister<Ability> ABILITIES =
            DeferredRegister.create(AbilityRegistry.ABILITY_REGISTRY_KEY, PAClasses.MOD_ID);

    public static final DeferredHolder<Ability, PickpocketAbility> PICKPOCKET =
            ABILITIES.register("pickpocket", PickpocketAbility::new);
    public static final DeferredHolder<Ability, ShadowSightAbility> SHADOW_SIGHT =
            ABILITIES.register("shadow_sight", ShadowSightAbility::new);
    public static final DeferredHolder<Ability, ShadowStepAbility> SHADOW_STEP =
            ABILITIES.register("shadow_step", ShadowStepAbility::new);
    public static final DeferredHolder<Ability, SmokeBombAbility> SMOKE_BOMB =
            ABILITIES.register("smoke_bomb", SmokeBombAbility::new);
    public static final DeferredHolder<Ability, StealthAbility> STEALTH =
            ABILITIES.register("stealth", StealthAbility::new);

    private ClassAbilities() {
    }

    public static void register(IEventBus modEventBus) {
        ABILITIES.register(modEventBus);
    }
}
