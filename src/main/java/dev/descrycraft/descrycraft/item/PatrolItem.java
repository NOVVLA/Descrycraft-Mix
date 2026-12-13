package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import dev.descrycraft.descrycraft.server.PatrolEvents;
import dev.descrycraft.descrycraft.server.BayonetCharge;
import dev.descrycraft.descrycraft.network.BayonetEvent;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PatrolItem extends Item {
    public static final int RELOAD_TICKS = 45;
    private static final Map<ServerPlayer, Long> NEXT = new WeakHashMap<>();
    private record Reload(ItemStack rifle, int slot, int end, int count) {}
    private static final Map<ServerPlayer, Reload> RELOADS = new WeakHashMap<>();
    public PatrolItem(Properties props) { super(props); }

    public static int rounds(ItemStack item) { return item.getOrDefault(ModDataComponents.ROUNDS.get(), 0); }
    @Override public boolean isBarVisible(ItemStack item) { return true; }
    @Override public int getBarWidth(ItemStack item) { return Math.round(13F * rounds(item) / 6); }
    @Override public int getBarColor(ItemStack item) { return 0xF1C65C; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.BOW; }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer owner && (BayonetCharge.busy(owner) || RELOADS.containsKey(owner))) return InteractionResult.FAIL;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    public static boolean aiming(Player player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(ModItems.PATROL.get());
    }

    public static double hipSpread(Player player) {
        return (fixed(player.getMainHandItem()) ? 1.15 : 1) * (!player.onGround() ? 0.065 : player.isSprinting() ? 0.055
                : player.isCrouching() ? 0.016 : player.getKnownMovement().horizontalDistanceSqr() > 0.002 ? 0.04 : 0.026);
    }

    public static boolean fixed(ItemStack stack) {
        return stack.is(ModItems.PATROL.get()) && stack.has(ModDataComponents.BAYONET.get());
    }

    public static boolean coolingDown(ServerPlayer player) {
        return RELOADS.containsKey(player) || player.tickCount * 3L < NEXT.getOrDefault(player, 0L);
    }

    private static int loadAmmo(ServerPlayer player, int limit, boolean consume) {
        if (player.getAbilities().instabuild) return limit;
        var inv = player.getInventory();
        int count = 0;
        for (int i = 0; i < inv.getContainerSize() && count < limit; i++) {
            var ammo = inv.getItem(i);
            if (!ammo.is(ModItems.AMMO.get())) continue;
            int take = Math.min(ammo.getCount(), limit - count);
            if (consume) ammo.shrink(take);
            count += take;
        }
        return count;
    }

    public static void tickReload(ServerPlayer player) {
        var reload = RELOADS.get(player);
        if (reload == null) return;
        if (!player.isAlive() || player.isSpectator() || player.getCamera() != player
                || reload.slot() != player.getInventory().getSelectedSlot() || reload.rifle() != player.getMainHandItem()
                || BayonetCharge.busy(player)) {
            RELOADS.remove(player);
            PacketDistributor.sendToPlayer(player, new BayonetEvent(BayonetEvent.RELOAD, reload.slot(), Vec3.ZERO));
            return;
        }
        if (player.tickCount < reload.end()) return;
        RELOADS.remove(player);
        int count = rounds(reload.rifle());
        int done = loadAmmo(player, Math.min(6 - count, reload.count()), true);
        reload.rifle().set(ModDataComponents.ROUNDS.get(), count + done);
        player.inventoryMenu.broadcastChanges();
    }

    public static void action(ServerPlayer player, boolean reload) {
        var stack = player.getMainHandItem();
        if (!stack.is(ModItems.PATROL.get()) || !player.isAlive() || player.isSpectator()
                || player.getCamera() != player || player.containerMenu != player.inventoryMenu) return;
        var level = player.level();
        long now = player.tickCount * 3L;
        long next = NEXT.getOrDefault(player, now);
        if (now < next || RELOADS.containsKey(player) || BayonetCharge.busy(player)) return;
        int count = rounds(stack);
        if (reload) {
            int added = loadAmmo(player, 6 - count, false);
            if (added == 0) return;
            int slot = player.getInventory().getSelectedSlot();
            RELOADS.put(player, new Reload(stack, slot, player.tickCount + RELOAD_TICKS, added));
            PacketDistributor.sendToPlayer(player, new BayonetEvent(BayonetEvent.RELOAD, slot, new Vec3(added, 0, 0)));
            player.stopUsingItem();
            player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            level.playSound(null, player.blockPosition(), SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 1, 1.6F);
        } else if (count > 0) {
            // 20 ticks per three clicks, preserving fractional timing at the rate limit.
            NEXT.put(player, (now - next <= 2 ? next : now) + 20);
            stack.set(ModDataComponents.ROUNDS.get(), count - 1);
            PatrolEvents.fire(player, aiming(player));
            player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 2, 0.75F);
        }
    }
}
