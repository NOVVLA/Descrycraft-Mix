package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.entity.ScanFilter;
import dev.descrycraft.descrycraft.network.FleetPayload;
import dev.descrycraft.descrycraft.network.ScanRequest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

final class ScanSettingsScreen extends Screen {
    private final Screen parent;
    private final int id;
    private int options;
    private AbstractSliderButton slider;

    ScanSettingsScreen(Screen parent, FleetPayload.Entry drone) {
        super(text("title"));
        this.parent = parent;
        id = drone.id();
        var level = Minecraft.getInstance().level;
        options = level != null && level.getEntity(id) instanceof dev.descrycraft.descrycraft.entity.ReconDroneEntity entity
                ? entity.scanOptions() : drone.scanOptions();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("scan.descrycraft." + key, args);
    }

    @Override protected void init() {
        int x = width / 2 - 130, y = height / 2 - 98;
        addRenderableWidget(Checkbox.builder(text("grass"), font).pos(x + 12, y + 29)
                .maxWidth(236).selected((options & ScanFilter.IGNORE_GRASS) != 0)
                .onValueChange((box, value) -> options = value ? options | 1 : options & ~1).build());
        addRenderableWidget(Checkbox.builder(text("filter"), font).pos(x + 12, y + 55)
                .maxWidth(236).selected((options & ScanFilter.ENABLED) != 0)
                .onValueChange((box, value) -> {
                    options = value ? options | 2 : options & ~2;
                    slider.active = value;
                }).build());
        slider = addRenderableWidget(new AbstractSliderButton(x + 12, y + 87, 236, 20,
                text("class" + ScanFilter.selected(options)), ScanFilter.selected(options) / 4.0) {
            @Override protected void updateMessage() { setMessage(text("class" + Math.round(value * 4))); }
            @Override protected void applyValue() { options = options & 3 | (int) Math.round(value * 4) << 2; }
        });
        slider.active = (options & ScanFilter.ENABLED) != 0;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(x + 80, y + 169, 100, 20).build());
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        int x = width / 2 - 130, y = height / 2 - 98;
        g.fill(x, y, x + 260, y + 196, 0xFB0B161E);
        g.outline(x, y, 260, 196, 0xFF385A64);
        super.extractRenderState(g, mx, my, partial);
        g.centeredText(font, title, width / 2, y + 10, 0xFF79E7DA);
        g.text(font, text("low"), x + 12, y + 112, 0xFF91A9B1, false);
        var high = text("high");
        g.text(font, high, x + 248 - font.width(high), y + 112, 0xFF91A9B1, false);
        for (int i = 0; i < 5; i++) {
            g.text(font, text("material" + i), x + 12 + (i % 2) * 120, y + 127 + (i / 2) * 12,
                    i == ScanFilter.selected(options) && (options & 2) != 0 ? 0xFF79E7DA : 0xFF91A9B1, false);
        }
    }

    @Override public void onClose() {
        ClientPacketDistributor.sendToServer(new ScanRequest(id, options));
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }
}
