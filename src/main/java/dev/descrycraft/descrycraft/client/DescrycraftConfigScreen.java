package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.config.DescrycraftConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import static dev.descrycraft.descrycraft.client.ConfigLayout.GAP;
import static dev.descrycraft.descrycraft.client.ConfigLayout.ROW;

/**
 * Client preferences only. Changes preview immediately, Done/Escape save once, Cancel restores
 * this session's edits across all tabs. The server's LOCAL configuration is never changed here.
 */
public final class DescrycraftConfigScreen extends Screen {
    private static final int SWATCH_SIZE = 18;
    private static final int SWATCH_GAP = 5;
    private static final String ACCENT = "descrycraft.config.hud.accent";
    private static final Component COLOR_ERROR = Component.translatable(ACCENT + ".invalid");
    private static final int[] SWATCHES = {
            0x3BE8FF, 0x4CFF9E, 0xFFC24B, 0xFF5C5C, 0xB07BFF, 0xF2F5F7,
    };

    private static final String[] TAB_KEYS = {
            "descrycraft.config.tab.flight",
            "descrycraft.config.tab.view",
            "descrycraft.config.tab.roll",
            "descrycraft.config.tab.detonation",
            "descrycraft.config.tab.hud",
            "descrycraft.config.tab.recon",
    };

    private final Screen parent;
    private final List<ModConfigSpec.ConfigValue<?>> pageValues = new ArrayList<>();
    private final Map<ModConfigSpec.ConfigValue<?>, Edit> edits = new HashMap<>();
    private int tab;
    private ConfigLayout layout;
    private ScrollableLayout page;
    private LinearLayout rows;
    private int rowWidth;
    private int controlWidth;
    private EditBox hexBox;
    private String initialColorText;
    private int previewColor;
    private String previewHex;

    public DescrycraftConfigScreen(Screen parent) {
        super(Component.translatable("descrycraft.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        double scroll = page == null ? 0 : page.getScrollAmount();
        String draft = hasColorDraft() ? hexBox.getValue() : null;
        hexBox = null;
        pageValues.clear();
        layout = ConfigLayout.fit(width, height);
        buildHeader();
        buildTabs();

        // Vanilla owns clipping, drag capture, scrollbar and keyboard focus traversal. Leave
        // room on both sides for the scrollbar and for the focus outlines on the first row.
        rows = LinearLayout.vertical().spacing(6);
        rowWidth = layout.pageWidth() - 2 * (AbstractScrollArea.SCROLLBAR_WIDTH + GAP);
        controlWidth = Math.min(Button.DEFAULT_WIDTH, rowWidth / 2 - GAP);
        switch (tab) {
            case 0 -> buildFlight();
            case 1 -> buildView();
            case 2 -> buildRoll();
            case 3 -> buildDetonation();
            case 4 -> buildHud();
            case 5 -> buildRecon();
        }
        if (hexBox != null && draft != null) hexBox.setValue(draft);
        page = new ScrollableLayout(minecraft, rows, layout.pageHeight());
        page.setScrollbarSpacing(GAP);
        page.arrangeElements();
        page.setX(layout.pageX());
        page.setY(layout.pageY());
        page.visitWidgets(widget -> {
            addRenderableWidget(widget);
            if (widget instanceof AbstractScrollArea area) area.setScrollAmount(scroll);
        });
        buildFooter();
    }

    @Override
    public void setFocused(@Nullable GuiEventListener focused) {
        // Mouse presses assign focus after the button runs. A tab or reset can have rebuilt
        // the screen already, so don't leave a detached button handling the next key press.
        if (focused == null || children().contains(focused)) super.setFocused(focused);
    }

    private void buildHeader() {
        int albumX = layout.left() + layout.width() - layout.actionWidth();
        addRenderableWidget(new StringWidget(layout.left() + GAP, layout.top(),
                albumX - layout.left() - GAP * 2, ROW, title, font));
        addRenderableWidget(Button.builder(Component.translatable("camera.descrycraft.plate.album"),
                        b -> CopperAlbumScreen.openAlbum(minecraft))
                .bounds(albumX, layout.top(), layout.actionWidth(), ROW)
                .tooltip(Tooltip.create(Component.translatable("camera.descrycraft.plate.album.tip", PlateFiles.FOLDER)))
                .build());
    }

    private void buildTabs() {
        for (int i = 0; i < TAB_KEYS.length; i++) {
            int index = i;
            Button button = Button.builder(Component.translatable(TAB_KEYS[i]), b -> switchTo(index))
                    .bounds(layout.tabX(i), layout.tabY(i), layout.tabWidth(), ROW)
                    .build();
            button.active = index != tab;
            addRenderableWidget(button);
        }
    }

    private void buildFooter() {
        addRenderableWidget(Button.builder(Component.translatable("descrycraft.config.reset"), b -> resetPage())
                .bounds(layout.actionX(0), layout.actionY(), layout.actionWidth(), ROW)
                .tooltip(Tooltip.create(Component.translatable("descrycraft.config.reset.tip")))
                .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> cancel())
                .bounds(layout.actionX(1), layout.actionY(), layout.actionWidth(), ROW)
                .tooltip(Tooltip.create(Component.translatable("descrycraft.config.cancel.tip")))
                .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(layout.actionX(2), layout.actionY(), layout.actionWidth(), ROW)
                .tooltip(Tooltip.create(Component.translatable("descrycraft.config.done.tip")))
                .build());
    }

    private void switchTo(int index) {
        commitColor();
        tab = index;
        page = null;
        hexBox = null;
        rebuildWidgets();
    }

    private void buildFlight() {
        addToggle(DescrycraftConfig.CLIENT.legacyFlight, "descrycraft.config.flight.legacyFlight");
        addToggle(DescrycraftConfig.CLIENT.comfortMode, "descrycraft.config.flight.comfortMode");
        addDouble(DescrycraftConfig.CLIENT.motionStrength, "descrycraft.config.flight.motionStrength", "");
        addDouble(DescrycraftConfig.CLIENT.interference, "descrycraft.config.flight.interference", "");
        addDouble(DescrycraftConfig.CLIENT.flightAcceleration, "descrycraft.config.flight.acceleration", "");
        addDouble(DescrycraftConfig.CLIENT.flightDeceleration, "descrycraft.config.flight.deceleration", "");
        addDouble(DescrycraftConfig.CLIENT.flightBankSpeedLoss, "descrycraft.config.flight.bankSpeedLoss", "");
        addDouble(DescrycraftConfig.CLIENT.flightDiveSpeedGain, "descrycraft.config.flight.diveSpeedGain", "");
        addDouble(DescrycraftConfig.CLIENT.lookGain, "descrycraft.config.look.gain", "x");
        addDouble(DescrycraftConfig.CLIENT.lookSmoothing, "descrycraft.config.look.smoothing", "s");
    }

    private void buildView() {
        addDouble(DescrycraftConfig.CLIENT.cameraBankShare, "descrycraft.config.camera.bankShare", "");
        addDouble(DescrycraftConfig.CLIENT.speedFovGain, "descrycraft.config.fov.speedGain", "");
        addDouble(DescrycraftConfig.CLIENT.speedFovEase, "descrycraft.config.fov.speedEase", "");
        addDouble(DescrycraftConfig.CLIENT.chargeFovGain, "descrycraft.config.fov.chargeGain", "x");
        addDouble(DescrycraftConfig.CLIENT.chargeFovEase, "descrycraft.config.fov.chargeEase", "");
        addDouble(DescrycraftConfig.CLIENT.chargeAimTau, "descrycraft.config.charge.aimTau", "s");
        addDouble(DescrycraftConfig.CLIENT.chargeAimGain, "descrycraft.config.charge.aimGain", "x");
        addDouble(DescrycraftConfig.CLIENT.signalMaxBlurRadius, "descrycraft.config.signal.maxBlurRadius", "px");
    }

    private void buildRoll() {
        addInt(DescrycraftConfig.CLIENT.rollTicks, "descrycraft.config.roll.ticks", "");
        addInt(DescrycraftConfig.CLIENT.rollCooldownTicks, "descrycraft.config.roll.cooldownTicks", "");
        addInt(DescrycraftConfig.CLIENT.rollerRecoverTicks, "descrycraft.config.roll.recoverTicks", "");
        addDouble(DescrycraftConfig.CLIENT.rollCameraShare, "descrycraft.config.roll.cameraShare", "");
        addDouble(DescrycraftConfig.CLIENT.rollerTurnsPerSecond, "descrycraft.config.roll.turnsPerSecond", "");
        addDouble(DescrycraftConfig.CLIENT.rollerFovGain, "descrycraft.config.roll.fovGain", "x");
    }

    private void buildDetonation() {
        addToggle(DescrycraftConfig.CLIENT.detonationShakeEnabled, "descrycraft.config.detonation.shakeEnabled");
        addDouble(DescrycraftConfig.CLIENT.detonationShakeSeconds, "descrycraft.config.detonation.shakeSeconds", "s");
        addDouble(DescrycraftConfig.CLIENT.detonationShakeDisplacement,
                "descrycraft.config.detonation.shakeDisplacement", "");
        addDouble(DescrycraftConfig.CLIENT.detonationShakeAngle, "descrycraft.config.detonation.shakeAngle", "°");
        addDouble(DescrycraftConfig.CLIENT.detonationRadialBlur, "descrycraft.config.detonation.radialBlur", "x");
        addInt(DescrycraftConfig.CLIENT.detonationTinnitusDelayMs,
                "descrycraft.config.detonation.tinnitusDelayMs", "ms");
        addDouble(DescrycraftConfig.CLIENT.detonationTinnitusVolume,
                "descrycraft.config.detonation.tinnitusVolume", "");
        addDouble(DescrycraftConfig.CLIENT.detonationTinnitusPitch,
                "descrycraft.config.detonation.tinnitusPitch", "x");
    }

    private void buildHud() {
        var color = DescrycraftConfig.CLIENT.hudAccentColor;
        initialColorText = HudColor.format(HudColor.parse(color.get(), DroneHud.DEFAULT_ACCENT));
        hexBox = new EditBox(font, controlWidth, ROW, Component.translatable(ACCENT));
        // Reject overlong input instead of silently saving a truncated six-digit prefix.
        hexBox.setMaxLength(32);
        hexBox.setResponder(this::previewHex);
        hexBox.setValue(initialColorText);
        addRow(hexBox, color, ACCENT, "");

        int paletteWidth = SWATCHES.length * (SWATCH_SIZE + SWATCH_GAP) - SWATCH_GAP;
        var palette = rows.addChild(LinearLayout.horizontal().spacing(rowWidth - controlWidth - paletteWidth));
        var choices = palette.addChild(LinearLayout.horizontal().spacing(SWATCH_GAP));
        for (int rgb : SWATCHES) {
            choices.addChild(new SwatchButton(rgb, () -> previewColor, this::pickColor));
        }
        palette.addChild(new StringWidget(controlWidth, SWATCH_SIZE, COLOR_ERROR.copy().withColor(0xFF9999), font) {
            @Override
            public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
                if (previewColor < 0) {
                    super.extractWidgetRenderState(g, mouseX, mouseY, tick);
                    return;
                }
                int x = getX(), y = getY();
                g.fill(x, y, x + 36, y + height, 0xFF141A1F);
                g.fill(x + 2, y + 2, x + 34, y + height - 2, 0xFF000000 | previewColor);
                g.text(getFont(), previewHex, x + 42, y + 5, 0xFFD9EFF3);
            }
        });

        addToggle(DescrycraftConfig.CLIENT.hudShowTelemetry, "descrycraft.config.hud.telemetry");
        addToggle(DescrycraftConfig.CLIENT.hudShowHints, "descrycraft.config.hud.hints");
    }

    private void buildRecon() {
        addToggle(DescrycraftConfig.CLIENT.markerShowDistance, "descrycraft.config.marker.showDistance");
        addToggle(DescrycraftConfig.CLIENT.markerEdgeIndicator, "descrycraft.config.marker.edgeIndicator");
        addInt(DescrycraftConfig.CLIENT.markerMaxLabels, "descrycraft.config.marker.maxLabels", "");
        addToggle(DescrycraftConfig.CLIENT.markerPilotMarker, "descrycraft.config.marker.pilotMarker");

        addToggle(DescrycraftConfig.CLIENT.alertShowBorder, "descrycraft.config.alert.showBorder");
        addToggle(DescrycraftConfig.CLIENT.alertShowDirection, "descrycraft.config.alert.showDirection");
        addInt(DescrycraftConfig.CLIENT.alertPulseTicks, "descrycraft.config.alert.pulseTicks", "");
        addDouble(DescrycraftConfig.CLIENT.alertMaxAlpha, "descrycraft.config.alert.maxAlpha", "");
    }

    private void addRow(AbstractWidget widget, ModConfigSpec.ConfigValue<?> value, String labelKey, String suffix) {
        pageValues.add(value);
        var row = rows.addChild(LinearLayout.horizontal().spacing(ConfigLayout.LABEL_GAP));
        var label = Component.translatable(labelKey);
        var text = row.addChild(new StringWidget(rowWidth - controlWidth - ConfigLayout.LABEL_GAP, ROW,
                label.copy().withColor(0xD9EFF3), font));
        row.addChild(widget);

        // The value is rendered separately so the same full label is available to the narrator
        // and to users hovering a clipped label in a translation or resource pack.
        MutableComponent message = label.copy().withStyle(ChatFormatting.AQUA);
        String hint = labelKey + ".tip";
        if (Language.getInstance().has(hint)) {
            message.append("\n").append(Component.translatable(hint).withStyle(ChatFormatting.WHITE));
        }
        Object original = value.getDefault();
        Component defaultText = original instanceof Boolean enabled ? toggleLabel(enabled)
                : Component.literal(original + suffix);
        message.append("\n").append(Component.translatable("descrycraft.config.default", defaultText)
                .withStyle(ChatFormatting.GRAY));
        var range = value.getSpec().getRange();
        if (range != null) {
            message.append("\n").append(Component.translatable("descrycraft.config.range",
                    range.getMin() + suffix, range.getMax() + suffix).withStyle(ChatFormatting.GRAY));
        }
        Tooltip tooltip = Tooltip.create(message);
        text.setTooltip(tooltip);
        widget.setTooltip(tooltip);
    }

    private void addDouble(ModConfigSpec.DoubleValue value, String labelKey, String suffix) {
        addSlider(value, labelKey, suffix, false, v -> update(value, v));
    }

    private void addInt(ModConfigSpec.IntValue value, String labelKey, String suffix) {
        addSlider(value, labelKey, suffix, true, v -> update(value, (int) Math.round(v)));
    }

    private void addSlider(ModConfigSpec.ConfigValue<? extends Number> value, String labelKey, String suffix,
                           boolean integer, DoubleConsumer writer) {
        var range = value.getSpec().getRange();
        double min = ((Number) range.getMin()).doubleValue();
        double max = ((Number) range.getMax()).doubleValue();
        ValueSlider slider = new ValueSlider(controlWidth, Component.translatable(labelKey), min, max,
                value.get().doubleValue(), integer, suffix, writer);
        addRow(slider, value, labelKey, suffix);
    }

    private void addToggle(ModConfigSpec.BooleanValue value, String labelKey) {
        Button button = Button.builder(toggleLabel(value.get()), b -> {
            update(value, !value.get());
            b.setMessage(toggleLabel(value.get()));
        }).width(controlWidth).createNarration(base -> Component.translatable(labelKey)
                .append(CommonComponents.SPACE).append(base.get())).build();
        addRow(button, value, labelKey, "");
    }

    private static Component toggleLabel(boolean on) {
        return Component.translatable(on ? "options.on" : "options.off");
    }

    private void previewHex(String text) {
        previewColor = HudColor.parse(text, -1);
        previewHex = previewColor < 0 ? "" : HudColor.format(previewColor);
        hexBox.setTextColor(previewColor < 0 ? 0xFFFF8484 : 0xFFE0E0E0);
        MutableComponent message = Component.translatable(ACCENT);
        if (previewColor < 0) message.append(CommonComponents.SPACE).append(COLOR_ERROR);
        hexBox.setMessage(message);
    }

    private void pickColor(int rgb) {
        hexBox.setValue(HudColor.format(rgb));
        commitColor();
    }

    private boolean hasColorDraft() {
        return hexBox != null && !hexBox.getValue().equals(initialColorText);
    }

    private void commitColor() {
        // An untouched input must not overwrite a configuration reloaded in the meantime.
        if (!hasColorDraft()) return;
        // A three-digit shorthand is also a prefix of a six-digit value. Never persist such a
        // prefix merely because it happened to be valid midway through an unfinished edit.
        int parsed = HudColor.parse(hexBox.getValue(), -1);
        var value = DescrycraftConfig.CLIENT.hudAccentColor;
        if (parsed >= 0) {
            if (parsed != HudColor.parse(value.get(), -1)) update(value, HudColor.format(parsed));
            initialColorText = hexBox.getValue();
        }
    }

    private <T> void update(ModConfigSpec.ConfigValue<T> value, T next) {
        if (write(value, next)) DescrycraftClient.applyClientConfig();
    }

    // Only undo changes still owned by this screen. A hot reload may have replaced a value
    // since it was last edited, in which case Cancel must preserve that newer configuration.
    private record Edit(Object original, Object last, Runnable undo) {}

    private <T> boolean write(ModConfigSpec.ConfigValue<T> value, T next) {
        T old = value.get();
        if (old.equals(next)) return false;
        Edit edit = edits.get(value);
        if (edit == null || !old.equals(edit.last)) {
            edit = new Edit(old, old, () -> value.set(old));
        }
        value.set(next);
        if (next.equals(edit.original)) edits.remove(value);
        else edits.put(value, new Edit(edit.original, next, edit.undo));
        return true;
    }

    private <T> void restoreDefault(ModConfigSpec.ConfigValue<T> value) {
        write(value, value.getDefault());
    }

    private void resetPage() {
        hexBox = null;
        pageValues.forEach(this::restoreDefault);
        DescrycraftClient.applyClientConfig();
        rebuildWidgets();
    }

    private void cancel() {
        rollback();
        minecraft.gui.setScreen(parent);
    }

    private void rollback() {
        hexBox = null;
        if (edits.isEmpty()) return;
        edits.forEach((value, edit) -> {
            if (value.get().equals(edit.last)) edit.undo.run();
        });
        edits.clear();
        DescrycraftClient.applyClientConfig();
    }

    @Override
    public void removed() {
        // A disconnect or another screen may replace this one without invoking onClose().
        rollback();
        super.removed();
    }

    @Override
    public void onClose() {
        commitColor();
        if (!edits.isEmpty()) DescrycraftConfig.CLIENT_SPEC.save();
        edits.clear();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBlurredBackground(GuiGraphicsExtractor graphics) {
        // NeoForge also draws covered screens. In 26.3 only one layer may request a
        // blur per frame, so leave it to the foreground screen while a layer is open.
        if (minecraft.gui.screen() == this) super.extractBlurredBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int x = layout.tabX(tab), y = layout.tabY(tab) + ROW - 2;
        graphics.fill(x + 1, y, x + layout.tabWidth() - 1, y + 1, 0xFF68DFEF);
        if (!layout.compact()) {
            int divider = layout.pageX() - 2;
            graphics.fill(divider, layout.pageY(), divider + 1, layout.pageY() + layout.pageHeight(), 0x40FFFFFF);
        }
    }

    private static final class ValueSlider extends AbstractSliderButton {
        private final Component label;
        private final double min;
        private final double max;
        private final boolean integer;
        private final String suffix;
        private final DoubleConsumer writer;

        ValueSlider(int width, Component label, double min, double max, double initial,
                    boolean integer, String suffix, DoubleConsumer writer) {
            super(0, 0, width, ROW, Component.empty(), max > min ? (initial - min) / (max - min) : 0);
            this.label = label;
            this.min = min;
            this.max = max;
            this.integer = integer;
            this.suffix = suffix;
            this.writer = writer;
            updateMessage();
        }

        private double current() {
            double raw = Math.clamp(min + (max - min) * value, min, max);
            return integer ? Math.round(raw) : raw;
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            return label.copy().append(CommonComponents.SPACE).append(super.createNarrationMessage());
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            // Native sliders move by one pixel. Large integer ranges would skip values,
            // and a small range could require several keystrokes before the number changes.
            if (integer && canChangeValue && max > min && (event.isLeft() || event.isRight())) {
                setValue((current() + (event.isRight() ? 1 : -1) - min) / (max - min));
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(display(current()) + suffix));
        }

        @Override
        protected void applyValue() {
            writer.accept(current());
        }

        private String display(double v) {
            if (integer) return Long.toString(Math.round(v));
            double span = max - min;
            int decimals = span >= 20.0D ? 1 : span >= 2.0D ? 2 : span >= 0.2D ? 3 : 4;
            return String.format(Locale.ROOT, "%." + decimals + "f", v);
        }
    }

    private static final class SwatchButton extends Button {
        private final int rgb;
        private final IntSupplier current;

        SwatchButton(int rgb, IntSupplier current, IntConsumer pick) {
            super(0, 0, SWATCH_SIZE, SWATCH_SIZE, Component.literal(HudColor.format(rgb)),
                    b -> pick.accept(rgb), DEFAULT_NARRATION);
            this.rgb = rgb;
            this.current = current;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            graphics.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFFFFFFFF : 0x60000000);
            graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xFF000000 | rgb);
            if (current.getAsInt() == rgb) {
                graphics.fill(x + 6, y + 6, x + width - 6, y + height - 6, 0xFF101418);
            }
        }
    }
}
