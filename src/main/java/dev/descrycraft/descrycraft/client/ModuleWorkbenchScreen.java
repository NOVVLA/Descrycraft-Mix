package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.item.DroneModuleItem;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.menu.ModuleWorkbenchMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public class ModuleWorkbenchScreen extends AbstractContainerScreen<ModuleWorkbenchMenu> {
    private static final int CYAN = 0xFF72E5D5, INK = 0xFFE5F1F5, MUTED = 0xFF899FA9;
    private final ItemStack[] icons = java.util.Arrays.stream(DroneModules.FLAGS)
            .mapToObj(DroneModules::moduleStack).toArray(ItemStack[]::new);
    private int selected = -1;
    private final boolean server;

    public ModuleWorkbenchScreen(ModuleWorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 308, menu.isServer() ? 110 : 236);
        this.server = menu.isServer();
    }

    private static Component label(String key) { return Component.translatable("bench.descrycraft." + key); }

    private void cycle(int delta) {
        var drones = menu.drones();
        if (!drones.isEmpty()) selected = drones.get(Math.floorMod(drones.indexOf(selected) + delta, drones.size()));
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        int x = mx - leftPos, y = my - topPos;
        g.fill(0, 0, imageWidth, imageHeight, 0xFC09161E);
        g.outline(0, 0, imageWidth, imageHeight, 0xFF42616B);
        g.text(font, title, 10, 8, CYAN, false);
        var drones = menu.drones();
        if (drones.isEmpty()) {
            selected = -1;
            g.centeredText(font, server ? Component.translatable("compute.descrycraft.none") : label("empty"),
                    154, imageHeight / 2, INK);
            return;
        }
        if (!drones.contains(selected)) selected = drones.getFirst();
        var hull = menu.getSlot(selected).getItem();
        String count = (drones.indexOf(selected) + 1) + " / " + drones.size();
        g.text(font, count, 296 - font.width(count), 8, MUTED, false);
        g.fill(8, 22, 300, 47, 0xFF162F3B);
        for (int bx : new int[]{8, 276}) {
            g.fill(bx, 22, bx + 24, 47, x >= bx && x < bx + 24 && y >= 22 && y < 47 ? 0xFF347279 : 0xFF214652);
            g.centeredText(font, bx == 8 ? "<" : ">", bx + 12, 30, CYAN);
        }
        g.item(hull, 39, 26);
        String slot = selected == Inventory.INVENTORY_SIZE ? label("offhand").getString() : "#" + (selected + 1);
        g.text(font, font.plainSubstrByWidth(hull.getHoverName().getString(), 168), 61, 30, INK, false);
        g.text(font, slot, 268 - font.width(slot), 30, CYAN, false);
        if (x >= 33 && x < 276 && y >= 22 && y < 47) g.setTooltipForNextFrame(font, hull, mx, my);
        if (server) {
            boolean loaded = DroneModules.has(DroneModules.of(hull), DroneModules.MODEL);
            for (int i = 0; i < 2; i++) {
                int by = 53 + i * 25;
                boolean current = loaded == (i == 0);
                g.fill(8, by, 300, by + 22, current ? 0xFF16403F : 0xFF112632);
                if (x >= 8 && x < 300 && y >= by && y < by + 22) g.outline(8, by, 292, 22, CYAN);
                g.outline(16, by + 6, 10, 10, current ? CYAN : MUTED);
                if (current) g.fill(18, by + 8, 24, by + 14, CYAN);
                g.text(font, Component.translatable(i == 0 ? "compute.descrycraft.model" : "compute.descrycraft.empty"),
                        34, by + 7, current ? CYAN : INK, false);
            }
            return;
        }
        for (int i = 0; i < icons.length; i++) {
            int bx = 8 + i % 2 * 148, by = 49 + i / 2 * 19, flag = DroneModules.FLAGS[i];
            boolean hover = x >= bx && x < bx + 144 && y >= by && y < by + 19;
            boolean fitted = DroneModules.has(DroneModules.of(hull), flag);
            var supply = menu.supply(flag);
            boolean can = fitted ? DroneModules.canRemove(DroneModules.of(hull), flag)
                    : !supply.isEmpty() && ((DroneModuleItem) icons[i].getItem()).canInstallOn(hull);
            boolean off = DroneModules.has(DroneModules.offOf(hull), flag);
            int color = fitted ? off ? 0xFFFFBF63 : CYAN : can ? INK : MUTED;
            g.fill(bx, by, bx + 144, by + 19, fitted ? 0xFF16403F : can ? 0xFF1A303B : 0xFF111F28);
            if (hover) g.outline(bx, by, 144, 19, color);
            g.item(icons[i], bx + 3, by + 2);
            g.text(font, font.plainSubstrByWidth(icons[i].getHoverName().getString(), 96), bx + 22, by + 6, color, false);
            String state = fitted ? off ? "OFF" : "ON" : can ? "+" : "–";
            g.text(font, state, bx + 138 - font.width(state), by + 6, color, false);
            if (hover) {
                String hint = can ? fitted ? "remove" : "install" : fitted ? "required"
                        : !((DroneModuleItem) icons[i].getItem()).canInstallOn(hull) ? "blocked" : "missing";
                g.setComponentTooltipForNextFrame(font, List.of(icons[i].getHoverName(),
                        Component.translatable(icons[i].getItem().getDescriptionId() + ".desc"), label(hint)), mx, my);
            }
        }
        g.centeredText(font, label("hint"), 154, 223, MUTED);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double x = event.x() - leftPos, y = event.y() - topPos;
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && y >= 22 && y < 47) {
            if (x >= 8 && x < 32) cycle(-1);
            if (x >= 276 && x < 300) cycle(1);
        }
        if (selected < 0 || x < 8 || x >= 300) return true;
        if (server) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && y >= 53 && y < 100 && (y - 53) % 25 < 22)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                        ModuleWorkbenchMenu.button(selected, DroneModules.MODEL, y >= 78));
            return true;
        }
        if (y < 49 || y >= 220 || (x - 8) % 148 >= 144) return true;
        int i = (int) ((y - 49) / 19) * 2 + (int) ((x - 8) / 148);
        boolean remove = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (i < icons.length && (remove || event.button() == InputConstants.MOUSE_BUTTON_LEFT)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                    ModuleWorkbenchMenu.button(selected, DroneModules.FLAGS[i], remove));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0) cycle(vertical > 0 ? -1 : 1);
        return true;
    }
}
