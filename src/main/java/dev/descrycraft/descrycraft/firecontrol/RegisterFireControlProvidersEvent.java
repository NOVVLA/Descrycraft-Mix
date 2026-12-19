package dev.descrycraft.descrycraft.firecontrol;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.bus.api.Event;

public final class RegisterFireControlProvidersEvent extends Event {
    private final Map<net.minecraft.resources.Identifier, FireControlProvider> providers = new HashMap<>();

    public void register(FireControlProvider provider) {
        if (providers.putIfAbsent(provider.id(), provider) != null)
            throw new IllegalArgumentException("Duplicate fire-control provider " + provider.id());
    }

    Map<net.minecraft.resources.Identifier, FireControlProvider> providers() { return Map.copyOf(providers); }
}
