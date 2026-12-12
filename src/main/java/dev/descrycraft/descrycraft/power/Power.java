package dev.descrycraft.descrycraft.power;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.BatteryItem;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class Power {
    public static volatile int mode;
    private static boolean external;
    public static boolean enabled() { return mode > 0 || mode == 0 && external; }

    public static void register(RegisterCapabilitiesEvent event) {
        external = BuiltInRegistries.BLOCK.stream().anyMatch(b ->
                !BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(Descrycraft.MOD_ID)
                && event.isBlockRegistered(Capabilities.Energy.BLOCK, b))
                || BuiltInRegistries.ITEM.stream().anyMatch(i ->
                !BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(Descrycraft.MOD_ID)
                && event.isItemRegistered(Capabilities.Energy.ITEM, i));
        event.registerBlock(Capabilities.Energy.BLOCK, (level, pos, state, be, side) ->
                be instanceof PoweredBlock device ? device.buffer : null, ModBlocks.SERVER.get(),
                ModBlocks.MODULE_WORKBENCH.get(), ModBlocks.FIELD_CAMERA.get(), ModBlocks.LAUNCH_BOX.get());
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) ->
                capacity(cell(stack)) > 0 ? new Charger(access) : null,
                ModItems.COPPER_BATTERY.get(), ModItems.GRAPHITE_BATTERY.get(), ModItems.RECON_DRONE.get(),
                ModItems.ATTACK_DRONE.get(), ModItems.REMOTE.get(), ModItems.FLIGHT_GOGGLES.get());
    }

    private static ItemStack cell(ItemStack stack) {
        return DroneModules.isDrone(stack) ? ReconDroneItem.batteryOf(stack) : stack;
    }

    private static int capacity(ItemStack stack) {
        if (stack.getItem() instanceof BatteryItem pack) return pack.capacity() * 1000;
        if (stack.is(ModItems.REMOTE.get())) return 10000;
        return stack.is(ModItems.FLIGHT_GOGGLES.get()) ? 24000 : 0;
    }

    public static int stored(ItemStack stack) {
        int cap = capacity(stack);
        if (stack.getItem() instanceof BatteryItem pack)
            return Math.min(cap, pack.chargeOf(stack) * 1000 +
                    Math.clamp(stack.getOrDefault(ModDataComponents.FE.get(), 0), 0, 999));
        return Math.clamp(stack.getOrDefault(ModDataComponents.FE.get(), cap), 0, cap);
    }

    public static void set(ItemStack stack, int fe) {
        fe = Math.clamp(fe, 0, capacity(stack));
        if (stack.getItem() instanceof BatteryItem pack) {
            pack.setCharge(stack, fe / 1000);
            fe %= 1000;
        }
        stack.set(ModDataComponents.FE.get(), fe);
    }

    public static void warn(Player player) {
        player.sendOverlayMessage(Component.translatable("message.descrycraft.no_power"));
    }

    @SubscribeEvent
    public static void wear(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide() || !enabled() || player.tickCount % 20 != 0 || player.isSpectator()) return;
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.is(ModItems.FLIGHT_GOGGLES.get()) && stored(head) > 0) {
            set(head, stored(head) - 20);
            if (stored(head) == 0) warn(player);
        }
    }

    private record Charger(ItemAccess access) implements EnergyHandler {
        private ItemStack current() { return access.getResource().toStack(); }
        @Override public long getAmountAsLong() { return stored(cell(current())); }
        @Override public long getCapacityAsLong() { return capacity(cell(current())); }
        @Override public int extract(int amount, TransactionContext tx) { return 0; }
        @Override public int insert(int amount, TransactionContext tx) {
            if (amount <= 0 || access.getAmount() != 1) return 0;
            ItemStack copy = current();
            ItemStack battery = cell(copy);
            int old = stored(battery);
            int accepted = Math.min(amount, capacity(battery) - old);
            if (accepted <= 0) return 0;
            set(battery, old + accepted);
            if (copy != battery) ReconDroneItem.setBattery(copy, battery);
            return access.exchange(ItemResource.of(copy), 1, tx) == 1 ? accepted : 0;
        }
    }
}
