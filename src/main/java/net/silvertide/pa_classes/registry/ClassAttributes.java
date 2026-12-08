package net.silvertide.pa_classes.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.silvertide.pa_classes.PAClasses;

public final class ClassAttributes {
    private static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(BuiltInRegistries.ATTRIBUTE, PAClasses.MOD_ID);

    public static final Holder<Attribute> STEALTH_BACKSTAB_DAMAGE = ATTRIBUTES.register("stealth_backstab_damage",
            () -> new RangedAttribute("attribute.pa_classes.stealth_backstab_damage", 0.0, 0.0, 10.0).setSyncable(true));

    private ClassAttributes() {
    }

    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
        modEventBus.addListener(ClassAttributes::addToPlayers);
    }

    private static void addToPlayers(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, STEALTH_BACKSTAB_DAMAGE);
    }
}
