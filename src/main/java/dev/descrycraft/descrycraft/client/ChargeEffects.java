package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.network.BayonetEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ChargeEffects {
    public static final net.minecraft.util.context.ContextKey<Boolean> FADED =
            new net.minecraft.util.context.ContextKey<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("descrycraft", "charge_faded"));
    private static long titleUntil, stopUntil;
    private static long personalUntil;
    private static int focus = -1;
    private static int locked = -1;

    static void clear() {
        titleUntil = stopUntil = 0;
        personalUntil = 0;
        focus = -1;
        locked = -1;
    }

    static void receive(BayonetEvent data, IPayloadContext context) {
        if (Minecraft.getInstance().level == null) return;
        if (data.kind() == BayonetEvent.EMERGENCY) {
            titleUntil = System.nanoTime() + 5_000_000_000L;
            var player = Minecraft.getInstance().player;
            if (player != null && player.getId() == data.actor()) personalUntil = titleUntil;
        } else if (data.kind() == BayonetEvent.IMPACT) {
            stopUntil = System.nanoTime() + 85_000_000L;
        } else if (data.kind() == BayonetEvent.FOCUS) {
            focus = data.actor();
        } else if (data.kind() == BayonetEvent.LOCKED) {
            locked = data.actor();
            if (locked < 0) focus = -1;
        } else if (data.kind() == BayonetEvent.RELOAD) {
            PatrolOverlay.reloadStarted(data.actor(), (int) data.point().x);
        }
    }

    static boolean emergency() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isAlive() && System.nanoTime() < personalUntil;
    }

    static void launched() { personalUntil = 0; }

    static boolean stopped() { return System.nanoTime() < stopUntil; }
    static boolean focused(int entityId) {
        var mc = Minecraft.getInstance();
        return focus >= 0 && focus != entityId && mc.player != null && BayonetOverlay.driven(mc.player)
                && mc.level.getEntity(focus) != null;
    }
    static int locked() { return locked; }

    static void render(GuiGraphicsExtractor g) {
        if (System.nanoTime() >= titleUntil || Minecraft.getInstance().player == null) return;
        var mc = Minecraft.getInstance();
        String[] lines = {"BAJONETT!", "VORW\u00c4RTS!"};
        int longest = Math.max(mc.font.width(lines[0]), mc.font.width(lines[1]));
        float size = Math.min(5F, Math.min((g.guiWidth() - 28F) / longest, (g.guiHeight() * .43F - 24) / 24));
        if (size <= 0) return;
        float cy = g.guiHeight() * .04F;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(g.guiWidth() / 2F, cy);
        pose.scale(size, size);
        for (int i = 0; i < lines.length; i++) {
            int x = -mc.font.width(lines[i]) / 2;
            g.text(mc.font, lines[i], x + 1, i * 12 + 1, 0xEF160204, false);
            g.text(mc.font, lines[i], x, i * 12, 0xFFFF2034, false);
        }
        pose.popMatrix();
        if (emergency() && !BayonetOverlay.busy()) {
            var hint = Component.translatable("bayonet.descrycraft.last_charge",
                    KeyMappings.BAYONET.getTranslatedKeyMessage());
            g.centeredText(mc.font, hint, g.guiWidth() / 2, (int) (cy + size * 23 + 4), 0xFFFFB5B5);
        }
    }
}
