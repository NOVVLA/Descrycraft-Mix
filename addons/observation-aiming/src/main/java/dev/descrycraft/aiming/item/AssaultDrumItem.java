package dev.descrycraft.aiming.item;

import dev.descrycraft.aiming.AmmoComponents;
import dev.descrycraft.aiming.ObservationAiming;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

public final class AssaultDrumItem extends Item {
    public static final int TRANSFER_TICKS = 20 * 20;
    public AssaultDrumItem(Properties properties) { super(properties); }
    public static int rounds(ItemStack stack) { return stack.getOrDefault(AmmoComponents.ROUNDS.get(), 0); }
    private static boolean hasBelt(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(ObservationAiming.AMMO_BELT.get())) return true;
        }
        return false;
    }
    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (rounds(stack) >= 100) return InteractionResult.FAIL;
        if (!hasBelt(player)) {
            player.sendOverlayMessage(Component.translatable("item.descryaiming.no_belt"));
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return TRANSFER_TICKS; }
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.BOW; }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof ServerPlayer player) || rounds(stack) >= 100) return stack;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var belt = player.getInventory().getItem(i);
            if (!belt.is(ObservationAiming.AMMO_BELT.get())) continue;
            belt.shrink(1);
            stack.set(AmmoComponents.ROUNDS.get(), 100);
            player.sendOverlayMessage(Component.translatable("item.descryaiming.drum_loaded"));
            player.inventoryMenu.broadcastChanges();
            break;
        }
        return stack;
    }
    @Override public boolean isBarVisible(ItemStack stack) { return rounds(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13F * rounds(stack) / 100); }
    @Override public int getBarColor(ItemStack stack) { return 0xDBB452; }
}
