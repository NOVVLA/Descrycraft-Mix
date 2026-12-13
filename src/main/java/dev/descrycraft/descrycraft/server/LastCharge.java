package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.BayonetEvent;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class LastCharge {
    private static final Map<ServerPlayer, LastCharge> ACTIVE = new WeakHashMap<>();
    private final ItemStack rifle;
    private final DamageSource fatal;
    private final long deadline;
    private boolean launched;
    private static ServerPlayer resolving;

    private LastCharge(ItemStack rifle, DamageSource fatal) {
        this.rifle = rifle;
        this.fatal = fatal;
        deadline = ChargeTime.now() + 5_000_000_000L;
    }

    private static ItemStack ready(ServerPlayer p) {
        for (int i = 0; i < 9; i++) {
            var stack = p.getInventory().getItem(i);
            if (PatrolItem.fixed(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    static boolean combat(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && (source.getEntity() instanceof Player || source.getEntity() instanceof Enemy);
    }

    public static boolean pending(ServerPlayer p) {
        var state = ACTIVE.get(p);
        return state != null && !state.launched && ChargeTime.now() < state.deadline;
    }

    static boolean canStart(ServerPlayer p) {
        var state = ACTIVE.get(p);
        return pending(p) && state.rifle == p.getMainHandItem() && PatrolItem.fixed(state.rifle);
    }

    static void launched(ServerPlayer p) {
        var state = ACTIVE.get(p);
        if (state != null) state.launched = true;
    }

    static void success(ServerPlayer p) {
        if (ACTIVE.remove(p) != null) p.setHealth(1);
    }

    static void fail(ServerPlayer p) {
        var state = ACTIVE.remove(p);
        if (state == null) return;
        BayonetCharge.cancel(p);
        resolving = p;
        try {
            p.setHealth(0);
            p.die(state.fatal);
        } finally {
            resolving = null;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isCanceled() || p == resolving) return;
        var state = ACTIVE.get(p);
        if (state != null) {
            if (!state.launched && ChargeTime.now() < state.deadline && combat(event.getSource())) {
                p.setHealth(1);
                event.setCanceled(true);
            } else {
                ACTIVE.remove(p);
                BayonetCharge.cancel(p);
            }
            return;
        }
        if (!combat(event.getSource()) || p.isSpectator()) return;
        var rifle = ready(p);
        if (rifle.isEmpty()) return;
        BayonetCharge.cancel(p);
        p.setHealth(1);
        event.setCanceled(true);
        ACTIVE.put(p, new LastCharge(rifle, event.getSource()));
        ChargeTime.slow(p.level().getServer());
        for (var viewer : p.level().getServer().getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(viewer, new BayonetEvent(BayonetEvent.EMERGENCY, p.getId(), p.position()));
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        for (var p : java.util.List.copyOf(ACTIVE.keySet())) {
            var state = ACTIVE.get(p);
            if (p.level().getServer() != event.getServer()) continue;
            if (!p.isAlive()) ACTIVE.remove(p);
            // Accept a wind-up started within the window, even if acceleration finishes later.
            else if (!state.launched && !BayonetCharge.accelerating(p) && ChargeTime.now() >= state.deadline) fail(p);
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) fail(p);
    }

    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) fail(p);
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { ACTIVE.clear(); }
}
