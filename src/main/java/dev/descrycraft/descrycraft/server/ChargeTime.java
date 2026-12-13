package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class ChargeTime {
    static LongSupplier clock = System::nanoTime;
    private static final Map<MinecraftServer, ChargeTime> ACTIVE = new WeakHashMap<>();
    private final float originalRate;
    private final boolean originalFrozen;
    private long slowUntil, stopUntil;
    private float appliedRate;
    private boolean appliedFrozen;

    private ChargeTime(MinecraftServer server) {
        var manager = server.tickRateManager();
        originalRate = appliedRate = manager.tickrate();
        originalFrozen = appliedFrozen = manager.isFrozen();
    }

    static long now() { return clock.getAsLong(); }

    static void slow(MinecraftServer server) {
        var state = ACTIVE.computeIfAbsent(server, ChargeTime::new);
        state.slowUntil = Math.max(state.slowUntil, now() + 5_000_000_000L);
        state.update(server);
    }

    static void impact(MinecraftServer server) {
        var state = ACTIVE.computeIfAbsent(server, ChargeTime::new);
        state.stopUntil = Math.max(state.stopUntil, now() + 75_000_000L);
        state.update(server);
    }

    private void update(MinecraftServer server) {
        var manager = server.tickRateManager();
        // Preserve a manual change without leaving our own temporary freeze or rate behind.
        boolean rateChanged = manager.tickrate() != appliedRate;
        boolean freezeChanged = manager.isFrozen() != appliedFrozen;
        if (rateChanged || freezeChanged) {
            if (!rateChanged && appliedRate != originalRate) manager.setTickRate(originalRate);
            if (!freezeChanged && appliedFrozen != originalFrozen) manager.setFrozen(originalFrozen);
            ACTIVE.remove(server);
            return;
        }
        long now = now();
        boolean stop = now < stopUntil;
        boolean slow = now < slowUntil;
        // Minecraft#getTickTargetMillis already follows this rate for local players.
        float rate = stop ? Math.max(20, originalRate) : slow ? Math.min(5, originalRate) : originalRate;
        boolean frozen = stop || originalFrozen;
        if (rate != appliedRate) manager.setTickRate(rate);
        if (frozen != appliedFrozen) manager.setFrozen(frozen);
        appliedRate = rate;
        appliedFrozen = frozen;
        if (!stop && !slow) ACTIVE.remove(server);
    }

    static void restore(MinecraftServer server) {
        var state = ACTIVE.get(server);
        if (state == null) return;
        state.slowUntil = state.stopUntil = 0;
        state.update(server);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Pre event) {
        var state = ACTIVE.get(event.getServer());
        if (state != null) state.update(event.getServer());
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        ACTIVE.remove(event.getServer());
    }
}
