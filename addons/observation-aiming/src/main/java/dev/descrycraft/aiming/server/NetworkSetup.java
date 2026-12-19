package dev.descrycraft.aiming.server;

import dev.descrycraft.aiming.network.LightShot;
import dev.descrycraft.aiming.network.ScopeState;
import dev.descrycraft.aiming.network.TrenchShot;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class NetworkSetup {
    private NetworkSetup() {}
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1")
                .playToServer(LightShot.TYPE, LightShot.STREAM_CODEC, LightShot::handle)
                .playToServer(TrenchShot.TYPE, TrenchShot.STREAM_CODEC, TrenchShot::handle);
        if (net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER)
            registrar.playToClient(ScopeState.TYPE, ScopeState.STREAM_CODEC, (packet, context) -> {});
    }
}
