package net.silvertide.pa_classes;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.silvertide.pa_classes.registry.ClassAbilities;
import net.silvertide.pa_classes.registry.ClassAttributes;

@Mod(PAClasses.MOD_ID)
public class PAClasses {
    public static final String MOD_ID = "pa_classes";

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public PAClasses(IEventBus modEventBus) {
        ClassAbilities.register(modEventBus);
        ClassAttributes.register(modEventBus);
    }
}
