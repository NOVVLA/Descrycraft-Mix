package dev.descrycraft.descrycraft.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.util.Util;

/** Review the exact pixels before committing to a local PNG. */
final class CopperCollageScreen extends CopperExportScreen {
    private final List<Path> files;
    private final boolean pause;
    private boolean started;
    private boolean closed;

    CopperCollageScreen(List<Path> files, boolean pause) {
        super("collage.title", "copper_collage",
                (game, w, h, pixels, now) -> PlateFiles.saveCollage(game, new CopperCollage(w, h, pixels), now));
        this.files = List.copyOf(files);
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
        addSaveButton(2);
        action(1, 2, CommonComponents.GUI_BACK, b -> onClose());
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
