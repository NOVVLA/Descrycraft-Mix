package dev.descrycraft.descrycraft.power;

import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import dev.descrycraft.descrycraft.menu.ModuleWorkbenchMenu;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class PowerCheck {
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void run(ServerPlayer player) {
        check(!Power.enabled(), "Self detection");
        var inv = player.getInventory();
        var level = player.level();
        var pos = new BlockPos(8, 225, 8);
        var old = player.position();
        Power.mode = 1;
        try {
            var pack = new ItemStack(ModItems.COPPER_BATTERY.get());
            Power.set(pack, 1000);
            var empty = ModItems.COPPER_BATTERY.get().drainedBy(pack, 1);
            check(!empty.isEmpty() && Power.stored(empty) == 0, "Spent battery");
            var hull = DroneModules.droneStack(DroneModules.COMPUTE, false);
            ReconDroneItem.setBattery(hull, empty);
            inv.setItem(0, hull);
            var slot = ItemAccess.forPlayerSlot(player, 0);
            var charger = Capabilities.Energy.ITEM.getCapability(hull, slot);
            check(charger != null && charger.getCapacityAsLong() == 25000, "Drone charger");
            try (var tx = Transaction.openRoot()) {
                check(charger.insert(1234, tx) == 1234, "Insert");
            }
            check(charger.getAmountAsLong() == 0, "Rollback");
            try (var tx = Transaction.openRoot()) {
                check(charger.insert(1234, tx) == 1234, "Charge");
                tx.commit();
            }
            check(Power.stored(ReconDroneItem.batteryOf(inv.getItem(0))) == 1234, "Lost remainder");
            player.setPos(8, 225, 10);
            level.setBlockAndUpdate(pos, ModBlocks.SERVER.get().defaultBlockState());
            var device = level.getCapability(Capabilities.Energy.BLOCK, pos, Direction.UP);
            var menu = new ModuleWorkbenchMenu(10, inv, ContainerLevelAccess.create(level, pos), true);
            int id = ModuleWorkbenchMenu.button(0, DroneModules.MODEL, false);
            check(device != null && !menu.clickMenuButton(player, id), "Unpowered server");
            try (var tx = Transaction.openRoot()) {
                check(device.insert(512, tx) == 512, "Block charge");
                tx.commit();
            }
            check(menu.clickMenuButton(player, id) && device.getAmountAsLong() == 12, "Program fee");
            System.out.println("Verified FE compatibility, fallback, transaction rollback, pack and device");
        } finally {
            Power.mode = 0;
            player.setPos(old);
            level.removeBlock(pos, false);
            inv.clearContent();
        }
    }
}
