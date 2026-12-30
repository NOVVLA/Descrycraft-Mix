package dev.descrycraft.descrycraft.client;

import com.mojang.logging.LogUtils;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.util.Util;

/** A read-only view of the player's existing copper print. No live scene or server connection. */
final class CopperPlateScreen extends CopperPrintScreen {
    private static final SystemToast.SystemToastId RESULT = new SystemToast.SystemToastId();
    private final Plate plate;
    private Button save;
    private Button album;
    private boolean saving;
    private boolean saved;

    CopperPlateScreen(Plate plate) {
        super("copper", "copper_print");
        this.plate = plate;
        detail = label("remaining", (plate.remaining() + 1199) / 1200);
        caption = label("plate");
        int count = plate.exposure().image().length();
        placeholder = label(count == 0 ? "plate.blank" : "plate.incomplete");
    }

    @Override
    protected void init() {
        // init also runs for GUI scale and window changes. Reuse the one developed texture.
        if (plate.exposure().image().length() == Photograph.SIZE && print == null) {
            showPrint(PhotoPrint.develop(plate.exposure(), true));
        }
        save = action(0, label("plate.save"), b -> savePrint());
        save.setTooltip(Tooltip.create(print == null ? placeholder : label("plate.save.tip", PlateFiles.FOLDER)));
        album = action(1, label("plate.album"), b -> CopperAlbumScreen.openAlbum(minecraft));
        album.setTooltip(Tooltip.create(label("plate.album.tip", PlateFiles.FOLDER)));
        action(2, CommonComponents.GUI_DONE, b -> onClose());
        updateButton();
    }

    private void updateButton() {
        save.active = print != null && !saving && !saved;
        save.setMessage(label(saving ? "plate.saving" : saved ? "plate.saved" : "plate.save"));
        album.active = !saving;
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
        updateButton();
        CompletableFuture.supplyAsync(() -> {
            try {
                return PlateFiles.save(game, w, h, pixels, now);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, Util.ioPool()).whenCompleteAsync(this::finished, minecraft);
    }

    private void finished(Path file, Throwable error) {
        saving = false;
        if (error != null) {
            captionColor = ERROR;
            LogUtils.getLogger().warn("Cannot save copper plate", error);
            caption = label("plate.failed");
        } else {
            saved = true;
            captionColor = 0xFFA0E5B7;
            caption = label("plate.file", file.getFileName().toString());
        }
        if (minecraft.gui.screen() == this) {
            updateButton();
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
