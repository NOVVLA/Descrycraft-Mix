package dev.descrycraft.descrycraft.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.util.Util;

/** Shared save lifecycle for a developed print and a collage preview. */
abstract class CopperExportScreen extends CopperPrintScreen {
    @FunctionalInterface
    interface Encoder {
        Path write(Path game, int width, int height, int[] pixels, LocalDateTime time) throws IOException;
    }

    private static final SystemToast.SystemToastId RESULT = new SystemToast.SystemToastId();
    private final Encoder encoder;
    protected Button save;
    protected boolean saving;
    private boolean saved;

    CopperExportScreen(String title, String texture, Encoder encoder) {
        super(title, texture);
        this.encoder = encoder;
    }

    protected final void addSaveButton(int columns) {
        save = action(0, columns, label("plate.save"), b -> savePrint());
    }

    protected final void previewChanged() {
        saved = false;
        captionColor = PAPER;
        updateButtons();
        triggerImmediateNarration(true);
    }

    protected void updateButtons() {
        save.active = print != null && !saving && !saved;
        save.setMessage(label(saving ? "plate.saving" : saved ? "plate.saved" : "plate.save"));
        save.setTooltip(Tooltip.create(print == null ? placeholder : label("plate.save.tip", PlateFiles.FOLDER)));
    }

    private void savePrint() {
        if (!save.active) return;
        // NativeImage belongs to the texture manager. Copy while it is still alive on the
        // render thread so closing the screen immediately after clicking is safe.
        var image = print.getPixels();
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = image.getPixels();
        Path game = minecraft.gameDirectory.toPath();
        LocalDateTime now = LocalDateTime.now();
        saving = true;
        captionColor = PAPER;
        caption = label("plate.saving");
        updateButtons();
        CompletableFuture.supplyAsync(() -> {
            try {
                return encoder.write(game, w, h, pixels, now);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, Util.ioPool()).whenCompleteAsync(this::finished, minecraft);
    }

    private void finished(Path file, Throwable error) {
        saving = false;
        if (error != null) {
            captionColor = ERROR;
            LogUtils.getLogger().warn("Cannot save local print", error);
            caption = label("plate.failed");
        } else {
            saved = true;
            captionColor = 0xFFA0E5B7;
            caption = label("plate.file", file.getFileName().toString());
        }
        if (print != null) updateButtons();
        if (minecraft.gui.screen() == this) {
            triggerImmediateNarration(true);
        } else if (error != null) {
            SystemToast.addOrUpdate(minecraft.gui.toastManager(), RESULT, title, caption);
        } else if (minecraft.level != null) {
            // A toast here would cover the page counter if the player immediately reopened
            // the album. Confirm background saves in the game's transient message area.
            minecraft.gui.hud.setOverlayMessage(caption, false);
        }
    }
}
