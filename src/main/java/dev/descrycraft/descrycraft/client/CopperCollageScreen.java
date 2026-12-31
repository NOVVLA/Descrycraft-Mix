package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** Review the exact pixels before committing to a local PNG. */
final class CopperCollageScreen extends CopperExportScreen {
    private final CopperCollage.Selection picks;
    private final List<CopperCollage.Panel> panels;
    private final List<PanelButton> buttons = new ArrayList<>();
    private final Runnable refreshPicker;
    private final boolean pause;
    private int selected = -1;
    private Component previousCaption;
    private int previousColor;
    private Button changeFrame;
    private Button undo;
    private Button redo;
    private boolean started;
    private boolean closed;

    CopperCollageScreen(CopperCollage.Selection picks, boolean pause, Runnable refreshPicker) {
        super("collage.title", "copper_collage",
                (game, w, h, pixels, now) -> PlateFiles.saveCollage(game, new CopperCollage(w, h, pixels), now));
        this.picks = picks;
        this.refreshPicker = refreshPicker;
        panels = CopperCollage.layout(picks.count());
        this.pause = pause;
        placeholder = label("plate.album.loading");
        caption = label("collage.review");
    }

    @Override
    public boolean isPauseScreen() {
        return pause;
    }

    @Override
    protected int headerRadius() {
        return 49;
    }

    @Override
    protected void init() {
        undo = addRenderableWidget(Button.builder(label("collage.undo"), b -> replay(false))
                .bounds(width / 2 - headerRadius(), 2, 47, 16).build());
        redo = addRenderableWidget(Button.builder(label("collage.redo"), b -> replay(true))
                .bounds(width / 2 + 2, 2, 47, 16).build());
        undo.setTooltip(Tooltip.create(label("collage.undo.tip")));
        redo.setTooltip(Tooltip.create(label("collage.redo.tip")));
        addSaveButton(3);
        changeFrame = action(1, label("frame." + picks.frame().key), b -> nextFrame());
        changeFrame.setTooltip(Tooltip.create(label("frame.tip")));
        action(2, CommonComponents.GUI_BACK, b -> onClose());
        buttons.clear();
        if (print != null) addPanels();
        updateButtons();
        if (started) return;
        started = true;
        List<Path> files = picks.snapshot();
        var frame = picks.frame();
        CompletableFuture.supplyAsync(() -> {
            try {
                return CopperCollage.compose(files, frame);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, Util.ioPool()).whenCompleteAsync((result, error) -> {
            if (closed) return;
            if (error == null) {
                upload(result.pixels(), result.width(), result.height());
                addPanels();
                detail = label("collage.size", result.width(), result.height());
            } else {
                LogUtils.getLogger().warn("Cannot prepare the selected prints", error);
                placeholder = label("plate.album.unreadable");
                caption = label("collage.failed");
                captionColor = ERROR;
            }
            updateButtons();
            if (minecraft.gui.screen() == this) triggerImmediateNarration(true);
        }, minecraft);
    }

    @Override
    protected void updateButtons() {
        super.updateButtons();
        if (selected >= 0) save.active = false;
        changeFrame.active = print != null && !saving && selected < 0;
        undo.active = changeFrame.active && picks.canUndo();
        redo.active = changeFrame.active && picks.canRedo();
        changeFrame.setMessage(label("frame." + picks.frame().key));
        for (var button : buttons) button.refresh();
    }

    private void nextFrame() {
        if (print == null || saving || selected >= 0) return;
        var image = print.getPixels();
        picks.nextFrame();
        picks.frame().paint(image::fillRect, image.getWidth(), image.getHeight(), panels);
        print.upload();
        caption = label("collage.review");
        previewChanged();
    }

    private void addPanels() {
        var area = collageArea();
        var pixels = print.getPixels();
        double sx = (double) area.width() / pixels.getWidth();
        double sy = (double) area.height() / pixels.getHeight();
        for (int i = 0; i < panels.size(); i++) {
            var panel = panels.get(i);
            int x = (int) Math.round(panel.x() * sx), y = (int) Math.round(panel.y() * sy);
            int right = (int) Math.round((panel.x() + panel.width()) * sx);
            int bottom = (int) Math.round((panel.y() + panel.height()) * sy);
            buttons.add(addRenderableWidget(new PanelButton(i, area.x() + x, area.y() + y,
                    right - x, bottom - y)));
        }
    }

    private void choose(int slot) {
        if (print == null || saving) return;
        if (selected < 0) {
            previousCaption = caption;
            previousColor = captionColor;
            selected = slot;
            caption = label("collage.chosen", slot + 1);
            captionColor = PAPER;
        } else if (selected == slot) {
            selected = -1;
            caption = previousCaption;
            captionColor = previousColor;
        } else {
            int first = selected;
            selected = -1;
            picks.swap(first, slot);
            exchange(first, slot, "collage.swapped");
            return;
        }
        updateButtons();
        triggerImmediateNarration(true);
    }

    private void exchange(int first, int second, String message) {
        var pixels = print.getPixels();
        CopperCollage.swap(panels.get(first), panels.get(second), pixels::getPixel, pixels::setPixel);
        print.upload();
        refreshPicker.run();
        caption = label(message, first + 1, second + 1);
        previewChanged();
    }

    private boolean replay(boolean forward) {
        if (!(forward ? redo : undo).active) return false;
        var move = forward ? picks.redo() : picks.undo();
        exchange(move.first(), move.second(), forward ? "collage.redone" : "collage.undone");
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDownWithQuirk() && !event.hasAltDown()) {
            if (event.key() == InputConstants.KEY_Z) return replay(event.hasShiftDown());
            if (event.key() == InputConstants.KEY_Y && !event.hasShiftDown()) return replay(true);
        }
        return super.keyPressed(event);
    }

    /** Overlays are GUI-only. The PNG contains just the photos and their frame. */
    private final class PanelButton extends Button {
        private final int slot;

        PanelButton(int slot, int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), b -> choose(slot), DEFAULT_NARRATION);
            this.slot = slot;
        }

        void refresh() {
            active = !saving;
            setMessage(selected < 0 ? label("collage.panel", slot + 1, panels.size())
                    : selected == slot ? label("collage.cancel", slot + 1)
                    : label("collage.target", selected + 1, slot + 1));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            if (!active || (selected < 0 && !isHoveredOrFocused())) return;
            int x = getX(), y = getY();
            boolean chosen = slot == selected;
            int edge = chosen ? 0xFFFFC472 : 0xFFFFFFFF;
            if (chosen || isHoveredOrFocused()) g.outline(x, y, width, height, edge);
            if (chosen) g.outline(x + 1, y + 1, width - 2, height - 2, edge);
            g.fill(x + 3, y + 3, x + 19, y + 18, 0xE5351F17);
            g.outline(x + 3, y + 3, 16, 15, edge);
            g.centeredText(font, String.valueOf(slot + 1), x + 11, y + 6, edge);
        }
    }

    @Override
    protected void extractPrint(GuiGraphicsExtractor g) {
        if (print == null) super.extractPrint(g);
        else extractCollage(g);
    }

    @Override
    public void removed() {
        closed = true;
        super.removed();
    }
}
