package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.FitRequest;
import dev.descrycraft.descrycraft.server.DroneFitting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

final class FittingWheel extends Screen {
    private static final int[] FLAGS = {0, DroneModules.HIGH_EXPLOSIVE, DroneModules.SMOKE};
    private static final int[] COLORS = {0xFFFFC760, 0xFFFF765D, 0xFF72E1EC};
    private static final double STEP = Math.PI * 2 / 3;
    private final int slot;
    private final ItemStack original;
    private final int current;
    private int selected;

    FittingWheel(Player player) {
        super(Component.translatable("fit.descrycraft.title"));
        slot = player.getInventory().getSelectedSlot();
        original = player.getMainHandItem().copy();
        current = DroneModules.activeOf(original) & DroneModules.PAYLOADS;
        for (int i = 0; i < FLAGS.length; i++) if (FLAGS[i] == current) selected = i;
    }

    static Component name(int flag) {
        return Component.translatable(flag == 0 ? "hud.descrycraft.air"
                : flag == DroneModules.SMOKE ? "hud.descrycraft.smoke" : "hud.descrycraft.he");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        var player = minecraft.player;
        if (player == null || !player.isAlive() || player.getInventory().getSelectedSlot() != slot
                || !ItemStack.matches(original, player.getMainHandItem())) onClose();
    }

    private int radius() {
        return Math.min(88, Math.min(width / 2 - 4, height / 2 - 28));
    }

    private int hit(double x, double y) {
        double dx = x - width / 2, dy = y - height / 2;
        double distance = Math.hypot(dx, dy);
        if (distance > radius() || distance < radius() * 0.41) return -1;
        return Math.floorMod((int) Math.round(Math.atan2(dx, -dy) / STEP), 3);
    }

    @Override
    public void mouseMoved(double x, double y) {
        int hover = hit(x, y);
        if (hover >= 0) selected = hover;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0) selected = Math.floorMod(selected - (int) Math.signum(vertical), FLAGS.length);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            onClose();
        } else if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && minecraft.player != null) {
            int choice = FLAGS[selected];
            if (choice != current && DroneFitting.available(minecraft.player, choice)) {
                ClientPacketDistributor.sendToServer(new FitRequest(slot, choice));
                onClose();
            }
        }
        return true;
    }

    private void point(DroneLoadoutScreen.QuadBatch batch, double angle, double distance, int color) {
        batch.vertex((float) (width / 2 + Math.sin(angle) * distance),
                (float) (height / 2 - Math.cos(angle) * distance), color);
    }

    private void arc(DroneLoadoutScreen.QuadBatch batch, int index, double inner, double outer, int color) {
        for (int k = 0; k < 36; k++) {
            double a = (index - 0.5) * STEP + 0.024 + k * (STEP - 0.048) / 36;
            double b = a + (STEP - 0.048) / 36;
            point(batch, a, outer, color);
            point(batch, a, inner, color);
            point(batch, b, inner, color);
            point(batch, b, outer, color);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractRenderState(g, mx, my, partial);
        if (minecraft.player == null) return;
        int x = width / 2, y = height / 2, r = radius();
        var batch = new DroneLoadoutScreen.QuadBatch(g);
        for (int i = 0; i < 3; i++) {
            arc(batch, i, r * 0.41, r - 3, i == selected ? 0xF12B424D : 0xE8111B23);
            arc(batch, i, r - 3, r, i == selected ? COLORS[i] : 0xAA54717B);
        }
        g.submitGuiElementRenderState(batch);
        g.centeredText(font, title, x, y - r - 17, 0xFFCEEBF2);
        for (int i = 0; i < 3; i++) {
            int px = x + (int) (Math.sin(i * STEP) * r * 0.69);
            int py = y - (int) (Math.cos(i * STEP) * r * 0.69);
            boolean ready = DroneFitting.available(minecraft.player, FLAGS[i]);
            g.item(i == 0 ? original : DroneModules.moduleStack(FLAGS[i]), px - 8, py - 13);
            g.centeredText(font, name(FLAGS[i]), px, py + 5, ready ? COLORS[i] : 0xFF899599);
        }
        int flag = FLAGS[selected];
        String status = flag == current ? "current" : DroneFitting.available(minecraft.player, flag) ? "start" : "missing";
        g.centeredText(font, name(flag), x, y - 10, COLORS[selected]);
        g.centeredText(font, Component.translatable("fit.descrycraft." + status), x, y + 3, 0xFFE7EEF2);
        g.centeredText(font, Component.translatable("fit.descrycraft.hint"), x, y + r + 10, 0xFFD0DADE);
    }
}
