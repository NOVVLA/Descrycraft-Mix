package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.network.RackStatus;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class PatrolOverlay {
    private static boolean ready, pressed;
    private static int previous, added, slot = -1;
    private static int fired = -100, reloaded = -100;
    private static float lastRaise, raise;
    private static double fov = 70;

    static void receive(RackStatus status, IPayloadContext ctx) { ready = status.ready(); }
    static void reset() {
        ready = pressed = false;
        slot = -1;
        previous = added = 0;
        fired = reloaded = -100;
        lastRaise = raise = 0;
    }

    static boolean held() {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.player.getMainHandItem().is(ModItems.PATROL.get())
                && !DroneController.isLinked() && mc.gui.screen() == null;
    }

    static boolean firstPerson() {
        return held() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    static void reloadStarted(int selected, int count) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.getInventory().getSelectedSlot() != selected || !held()) return;
        slot = selected;
        previous = PatrolItem.rounds(player.getMainHandItem());
        added = count;
        reloaded = count > 0 ? player.tickCount : -100;
    }

    private static boolean loading(int tick) {
        return tick - reloaded < PatrolItem.RELOAD_TICKS;
    }

    static void input() {
        var mc = Minecraft.getInstance();
        boolean down = mc.options.keyAttack.isDown();
        if (!held()) {
            reset();
            pressed = down;
            return;
        }
        var player = mc.player;
        int tick = player.tickCount;
        int selected = player.getInventory().getSelectedSlot();
        int rounds = PatrolItem.rounds(player.getMainHandItem());
        if (selected != slot) {
            reset();
            slot = selected;
        } else if (rounds == previous - 1) {
            fired = tick;
            float kick = (raise > .8F ? 1.15F : 2.25F) * 2;
            if (PatrolItem.fixed(player.getMainHandItem())) kick *= 1.12F;
            player.setXRot(Math.max(-90, player.getXRot() - kick));
            player.setYRot(player.getYRot() + (player.getRandom().nextFloat() - .5F) * kick * .54F);
        }
        previous = rounds;
        boolean aiming = PatrolItem.aiming(player) && !loading(tick) && !BayonetOverlay.busy();
        if (!PatrolItem.aiming(player)) ready = false;
        lastRaise = raise;
        raise = Mth.clamp(raise + (aiming && firstPerson() ? .16F : -.22F), 0, 1);

        boolean click = false;
        while (mc.options.keyAttack.consumeClick()) click = true;
        boolean reload = false;
        while (KeyMappings.RECALL.consumeClick()) reload = true;
        if (!BayonetOverlay.busy() && !loading(tick) && (reload || (!pressed && (click || down)))) {
            int action = reload ? DroneActionPayload.ACTION_RELOAD : DroneActionPayload.ACTION_PATROL;
            ClientPacketDistributor.sendToServer(new DroneActionPayload(action, -1));
        }
        pressed = down;
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static void turn(CalculatePlayerTurnEvent event) {
        if (!firstPerson() || raise == 0 && lastRaise == 0) return;
        double factor = 1 - .75 * aim();
        // Vanilla applies a cubic response to this value. Scale the actual motion, not the slider.
        double raw = event.getMouseSensitivity() * .6 + .2;
        event.setMouseSensitivity((raw * Math.cbrt(factor) - .2) / .6);
    }

    static float aim() {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        return ease(Mth.lerp(partial, lastRaise, raise));
    }

    static void setFov(double value) { fov = value; }
    static boolean ready() { return ready; }
    static float shot(float tick) { return tick - fired; }
    static float reload(float tick) { return (tick - reloaded) / PatrolItem.RELOAD_TICKS; }
    static int added() { return added; }

    static void render(GuiGraphicsExtractor g) {
        var mc = Minecraft.getInstance();
        if (!held() || mc.gui.hud.isHidden()) return;
        int x = g.guiWidth()/2, y = g.guiHeight()/2;
        float tick = mc.player.tickCount + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        BayonetOverlay.hud(g, tick);
        if (ChargeEffects.locked() >= 0) {
            var target = mc.level == null ? null : mc.level.getEntity(ChargeEffects.locked());
            var label = target == null ? Component.translatable("bayonet.descrycraft.locked")
                    : Component.translatable("bayonet.descrycraft.locked_name", target.getDisplayName());
            g.centeredText(mc.font, label, x, y - 24, 0xFFFFE86A);
        }
        if (firstPerson() && !BayonetOverlay.busy() && aim() < .55F && reload(tick) >= 1) {
            double radius = y * PatrolItem.hipSpread(mc.player) / Math.tan(Math.toRadians(fov) / 2);
            int gap = Math.max(3, (int) Math.round(radius + 6 * ease(1 - shot(tick) / 5)));
            int ink = 0xF5FFF3D6;
            for (int sign : new int[]{-1, 1}) {
                int u = x + sign * (gap + 2), v = y + sign * (gap + 2);
                g.fill(u-3, y-1, u+4, y+2, 0x80000000);
                g.fill(x-1, v-3, x+2, v+4, 0x80000000);
                g.fill(u-2, y, u+3, y+1, ink);
                g.fill(x, v-2, x+1, v+3, ink);
            }
        }
        int rounds = PatrolItem.rounds(mc.player.getMainHandItem());
        g.text(mc.font, rounds + " / 6", g.guiWidth()-48, g.guiHeight()-30, 0xFFFFDF92, true);
    }
}
