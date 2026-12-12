package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.FitProgress;
import dev.descrycraft.descrycraft.network.FitRequest;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class DroneFitting {
    public static final int DURATION = 200;
    private record Job(int slot, ItemStack snapshot, int flag, int start) {}
    private static final Map<ServerPlayer, Job> JOBS = new IdentityHashMap<>();

    public static boolean eligible(ItemStack stack) {
        return DroneModules.isDrone(stack) && DroneModules.attackHull(stack) && stack.getCount() == 1
                && Integer.bitCount(DroneModules.of(stack) & DroneModules.PAYLOADS) <= 1;
    }

    public static boolean validFlag(int flag) {
        return flag == 0 || flag == DroneModules.HIGH_EXPLOSIVE || flag == DroneModules.SMOKE;
    }

    private static ItemStack supply(Player player, int flag) {
        if (flag == 0) return ItemStack.EMPTY;
        ItemStack sample = DroneModules.moduleStack(flag);
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.is(sample.getItem())) return stack;
        }
        ItemStack other = player.getOffhandItem();
        return other.is(sample.getItem()) ? other : ItemStack.EMPTY;
    }

    public static boolean available(Player player, int flag) {
        return validFlag(flag) && (flag == 0 || player.getAbilities().instabuild
                || (DroneModules.of(player.getMainHandItem()) & flag) != 0 || !supply(player, flag).isEmpty());
    }

    public static void request(FitRequest packet, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) start(player, packet);
    }

    public static void start(ServerPlayer player, FitRequest packet) {
        if (JOBS.containsKey(player)) return;
        ItemStack held = player.getMainHandItem();
        int flag = packet.flag();
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem()
                || packet.slot() != player.getInventory().getSelectedSlot() || !eligible(held)
                || !available(player, flag) || (DroneModules.activeOf(held) & DroneModules.PAYLOADS) == flag) return;
        JOBS.put(player, new Job(packet.slot(), held.copy(), flag, player.tickCount));
        PacketDistributor.sendToPlayer(player, new FitProgress(flag, 0));
    }

    // No inventory reservation. Validate again and commit only on the final server tick.
    private static boolean exchange(Player player, int flag) {
        ItemStack held = player.getMainHandItem();
        if (!eligible(held) || !available(player, flag)) return false;
        int old = DroneModules.of(held) & DroneModules.PAYLOADS;
        ItemStack result = held.copy();
        ItemStack refund = ItemStack.EMPTY;
        if (flag != old) {
            if (old != 0) refund = DroneModules.remove(result, old);
            if (flag != 0) DroneModules.install(result, flag);
        }
        DroneModules.setOff(result, DroneModules.offOf(result) & ~DroneModules.PAYLOADS);
        if ((DroneModules.activeOf(result) & DroneModules.PAYLOADS) != flag) return false;
        if (!player.getAbilities().instabuild && flag != 0 && flag != old) supply(player, flag).shrink(1);
        player.setItemInHand(InteractionHand.MAIN_HAND, result);
        if (!refund.isEmpty()) player.getInventory().placeItemBackInInventory(refund, Prediction.SERVER_ONLY);
        player.containerMenu.broadcastChanges();
        return true;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Job job = JOBS.get(player);
        if (job == null) return;
        int elapsed = player.tickCount - job.start;
        boolean valid = player.isAlive() && !player.isSpectator() && !player.isUsingItem()
                && job.slot == player.getInventory().getSelectedSlot()
                && ItemStack.matches(player.getMainHandItem(), job.snapshot) && available(player, job.flag);
        if (valid && elapsed < DURATION) {
            if (elapsed > 0 && elapsed % 20 == 0) {
                player.swing(InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
                PacketDistributor.sendToPlayer(player, new FitProgress(job.flag, elapsed));
            }
            return;
        }
        JOBS.remove(player);
        boolean success = valid && exchange(player, job.flag);
        PacketDistributor.sendToPlayer(player, new FitProgress(job.flag, DURATION));
        player.sendOverlayMessage(Component.translatable(success ? "fit.descrycraft.done" : "fit.descrycraft.cancel"));
        if (success) player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_STAND_PLACE,
                SoundSource.PLAYERS, 0.55F, 1.3F);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        JOBS.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        JOBS.clear();
    }
}
