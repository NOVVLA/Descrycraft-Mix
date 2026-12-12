package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import dev.descrycraft.descrycraft.server.PatrolEvents;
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

public final class PatrolItem extends Item {
    private static final Map<ServerPlayer, Long> NEXT = new WeakHashMap<>();
    public PatrolItem(Properties props) { super(props); }

    public static int rounds(ItemStack item) { return item.getOrDefault(ModDataComponents.ROUNDS.get(), 0); }
    @Override public boolean isBarVisible(ItemStack item) { return true; }
    @Override public int getBarWidth(ItemStack item) { return Math.round(13F * rounds(item) / 6); }
    @Override public int getBarColor(ItemStack item) { return 0xF1C65C; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.BOW; }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    public static boolean aiming(Player player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(ModItems.PATROL.get());
    }

    public static void action(ServerPlayer player, boolean reload) {
        var stack = player.getMainHandItem();
        if (!stack.is(ModItems.PATROL.get()) || !player.isAlive() || player.isSpectator()
                || player.getCamera() != player || player.containerMenu != player.inventoryMenu) return;
        var level = player.level();
        long now = player.tickCount * 3L;
        long next = NEXT.getOrDefault(player, now);
        if (now < next) return;
        int count = rounds(stack);
        if (reload) {
            if (count == 6) return;
            int added = player.getAbilities().instabuild ? 6 - count : 0;
            var inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize() && count + added < 6; i++) {
                var ammo = inv.getItem(i);
                if (!ammo.is(ModItems.AMMO.get())) continue;
                int take = Math.min(ammo.getCount(), 6 - count - added);
                ammo.shrink(take);
                added += take;
            }
            if (added == 0) return;
            stack.set(ModDataComponents.ROUNDS.get(), count + added);
            NEXT.put(player, now + 45);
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
