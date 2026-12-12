package dev.descrycraft.descrycraft.menu;

import dev.descrycraft.descrycraft.item.DroneModuleItem;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModMenus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The bench edits inventory items in place. No staging slots or result stack to duplicate. */
public class ModuleWorkbenchMenu extends AbstractContainerMenu {
    private final Inventory inventory;
    private final ContainerLevelAccess access;

    public ModuleWorkbenchMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public ModuleWorkbenchMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(ModMenus.MODULE_WORKBENCH.get(), id);
        this.inventory = inventory;
        this.access = access;
        for (int i = 0; i <= Inventory.INVENTORY_SIZE; i++) {
            int slot = i == Inventory.INVENTORY_SIZE ? Inventory.SLOT_OFFHAND : i;
            addSlot(new Slot(inventory, slot, 0, 0) {
                @Override public boolean isActive() { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
    }

    public List<Integer> drones() {
        List<Integer> result = new ArrayList<>();
        for (var slot : slots) {
            if (DroneModules.isDrone(slot.getItem()) && slot.getItem().getCount() == 1) result.add(slot.index);
        }
        return result;
    }

    public ItemStack supply(int flag) {
        ItemStack best = ItemStack.EMPTY;
        for (var slot : slots) {
            var stack = slot.getItem();
            if (stack.getItem() instanceof DroneModuleItem board && board.flag() == flag
                    && (best.isEmpty() || stack.getDamageValue() < best.getDamageValue())) best = stack;
        }
        return best;
    }

    // Encode intent separately so a repeated install packet cannot remove a newly fitted module.
    public static int button(int slot, int flag, boolean remove) {
        return (flag << 7) | (remove ? 64 : 0) | slot;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int index = id & 63, flag = id >>> 7;
        if (player != inventory.player || player.isSpectator() || !stillValid(player)
                || index >= slots.size() || Integer.bitCount(flag) != 1 || (flag & DroneModules.ALL) == 0) return false;
        Slot slot = slots.get(index);
        ItemStack hull = slot.getItem();
        if (!DroneModules.isDrone(hull) || hull.getCount() != 1) return false;
        ItemStack result = hull.copy();
        if ((id & 64) != 0) {
            ItemStack returned = DroneModules.remove(result, flag);
            if (returned.isEmpty()) return false;
            if (inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(returned) < 0) {
                player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("bench.descrycraft.full"));
                return false;
            }
            if (!inventory.add(returned)) return false;
        } else {
            ItemStack supply = supply(flag);
            if (!(supply.getItem() instanceof DroneModuleItem board) || !board.canInstallOn(hull)) return false;
            DroneModules.install(result, flag);
            if (flag == DroneModules.JET) DroneModules.setJetWear(result, supply.getDamageValue());
            supply.shrink(1);
        }
        slot.set(result);
        inventory.setChanged();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.MODULE_WORKBENCH.get());
    }
}
