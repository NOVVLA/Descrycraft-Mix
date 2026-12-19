package dev.descrycraft.aiming.server;

import dev.descrycraft.aiming.ObservationAiming;
import dev.descrycraft.descrycraft.firecontrol.RegisterFireControlProvidersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = ObservationAiming.ID)
public final class ProviderRegistration {
    private ProviderRegistration() {}
    public static void register() {}
    @SubscribeEvent
    public static void registerProviders(RegisterFireControlProvidersEvent event) {
        event.register(MG15FireControl.INSTANCE);
    }
}
