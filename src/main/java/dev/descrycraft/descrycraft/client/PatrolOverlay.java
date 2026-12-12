package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.network.RackStatus;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class PatrolOverlay {
    private static boolean ready;
    private static boolean pressed;
    private static int previous, pulse;

    static void receive(RackStatus status, IPayloadContext ctx) { ready = status.ready(); }
    static void reset() { ready = false; previous = pulse = 0; }

    static boolean held() {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().is(ModItems.PATROL.get())
                && !DroneController.isLinked() && mc.gui.screen() == null;
    }

    static boolean scoped() {
        var mc = Minecraft.getInstance();
        return held() && mc.options.getCameraType().isFirstPerson() && PatrolItem.aiming(mc.player);
    }

    static void input() {
        var mc = Minecraft.getInstance();
        boolean down = mc.options.keyAttack.isDown();
        if (!held()) {
            previous = pulse = 0;
            pressed = down;
            return;
        }
        boolean click = false;
        while (mc.options.keyAttack.consumeClick()) click = true;
        boolean reload = false;
        while (KeyMappings.RECALL.consumeClick()) reload = true;
        if (reload || (!pressed && (click || down))) {
            int action = reload ? DroneActionPayload.ACTION_RELOAD : DroneActionPayload.ACTION_PATROL;
            ClientPacketDistributor.sendToServer(new DroneActionPayload(action, -1));
        }
        pressed = down;
        int rounds = PatrolItem.rounds(mc.player.getMainHandItem());
        if (pulse > 0) pulse--;
        if (rounds < previous) pulse = 4;
        previous = rounds;
    }

    static void render(GuiGraphicsExtractor g) {
        var mc = Minecraft.getInstance();
        if (!held() || mc.gui.hud.isHidden()) return;
        int x = g.guiWidth()/2, y = g.guiHeight()/2;
        if (scoped()) {
            int radius = Math.min(x, y) * 9/10;
            int rim = ready ? 0xFFFF3323 : 0xFF786F5F;
            g.fill(0,0,g.guiWidth(),y-radius,0xFF050505);
            g.fill(0,y+radius,g.guiWidth(),g.guiHeight(),0xFF050505);
            for (int row = -radius; row < radius; row++) {
                int dx = (int) Math.sqrt(radius*radius - row*row);
                int inner = (int) Math.sqrt(Math.max(0,(radius-3)*(radius-3) - row*row));
                g.fill(0,y+row,x-dx,y+row+1,0xFF050505);
                g.fill(x+dx,y+row,g.guiWidth(),y+row+1,0xFF050505);
                g.fill(x-dx,y+row,x-inner,y+row+1,rim);
                g.fill(x+inner,y+row,x+dx,y+row+1,rim);
            }
            g.fill(x-radius+3,y,x+radius-3,y+1,0xEE0A0908);
            g.fill(x,y-radius+3,x+1,y+radius-3,0xEE0A0908);
        }
        if (pulse > 0) g.fill(x-1,y-1,x+2,y+2,(pulse*44 << 24) | 0xFFDD55);
        g.text(mc.font, previous + " / 6", g.guiWidth()-48, g.guiHeight()-30, 0xFFFFDF92, true);
    }
}
