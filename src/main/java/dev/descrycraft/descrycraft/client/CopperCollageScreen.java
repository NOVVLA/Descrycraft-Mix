package dev.descrycraft.descrycraft.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.util.Util;

/** Review the exact pixels before committing to a local PNG. */
final class CopperCollageScreen extends CopperExportScreen {
    private final List<Path> files;
    private final List<CopperCollage.Panel> panels;
    private final boolean pause;
    private CopperFrame frame = CopperFrame.COPPER;
    private Button changeFrame;
    private boolean started;
    private boolean closed;

    CopperCollageScreen(List<Path> files, boolean pause) {
        super("collage.title", "copper_collage",
                (game, w, h, pixels, now) -> PlateFiles.saveCollage(game, new CopperCollage(w, h, pixels), now));
        this.files = List.copyOf(files);
        panels = CopperCollage.layout(files.size());
        this.pause = pause;
        placeholder = label("plate.album.loading");
        caption = label("collage.review");
    }

    @Override
    public boolean isPauseScreen() {
        return pause;
    }

    @Override
    protected void init() {
        addSaveButton(3);
        changeFrame = action(1, label("frame." + frame.key), b -> nextFrame());
        changeFrame.setTooltip(Tooltip.create(label("frame.tip")));
        action(2, CommonComponents.GUI_BACK, b -> onClose());
        updateButtons();
        if (started) return;
        started = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return CopperCollage.compose(files);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, Util.ioPool()).whenCompleteAsync((result, error) -> {
            if (closed) return;
            if (error == null) {
                upload(result.pixels(), result.width(), result.height());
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
        changeFrame.active = print != null && !saving;
        changeFrame.setMessage(label("frame." + frame.key));
    }

    private void nextFrame() {
        if (print == null || saving) return;
        var image = print.getPixels();
        frame = frame.next();
        frame.paint(image::fillRect, image.getWidth(), image.getHeight(), panels);
        print.upload();
        caption = label("collage.review");
        previewChanged();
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
