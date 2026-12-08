package net.silvertide.pa_classes.event;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.silvertide.pa_classes.PAClasses;
import net.silvertide.pa_classes.ability.PickpocketAbility;

@EventBusSubscriber(modid = PAClasses.MOD_ID)
public final class PickpocketEventHandlers {
    private PickpocketEventHandlers() {
    }

    @SubscribeEvent
    public static void keepPickpocketMarkThroughConversion(LivingConversionEvent.Post event) {
        if (PickpocketAbility.isPickpocketed(event.getEntity())) {
            PickpocketAbility.markPickpocketed(event.getOutcome());
        }
    }
}
