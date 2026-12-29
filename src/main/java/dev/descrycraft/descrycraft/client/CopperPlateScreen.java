package dev.descrycraft.descrycraft.client;

import com.mojang.logging.LogUtils;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/** A read-only view of the player's existing copper print. No live scene or server connection. */
final class CopperPlateScreen extends Screen {
    private static final Identifier IMAGE = DescrycraftClient.id("copper_print");
    private static final SystemToast.SystemToastId RESULT = new SystemToast.SystemToastId();
    private static final int PAPER = 0xFFF6DEC2;
    private static final int COPPER = 0xFFEFA76F;

    private final Plate plate;
    private final boolean fromWorld;
    private final Component remaining;
    private final Component blank;
    private Component caption = label("plate");
    private DynamicTexture print;
    private Button save;
    private boolean saving;
    private boolean failed;
    private Path saved;

    CopperPlateScreen(Plate plate) {
        super(label("copper"));
        this.plate = plate;
        this.fromWorld = minecraft.level != null;
        this.remaining = label("remaining", (plate.remaining() + 1199) / 1200);
        int count = plate.exposure().image().length();
        this.blank = count == Photograph.SIZE ? null : label(count == 0 ? "plate.blank" : "plate.incomplete");
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("camera.descrycraft." + key, args);
    }

    @Override
    protected void init() {
        // init also runs for GUI scale and window changes. Reuse the one developed texture.
        if (blank == null && print == null) {
            print = PhotoPrint.develop(plate.exposure(), true);
            minecraft.getTextureManager().register(IMAGE, print);
        }
        int buttonWidth = Math.min(130, (width - 24) / 2);
        save = addRenderableWidget(Button.builder(label("plate.save"), b -> savePrint())
                .bounds(width / 2 - buttonWidth - 3, height - 28, buttonWidth, 20)
                .tooltip(Tooltip.create(blank == null ? label("plate.save.tip", PlateFiles.FOLDER) : blank))
                .build());
        updateButton();
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 + 3, height - 28, buttonWidth, 20).build());
    }

    private void updateButton() {
        save.active = print != null && !saving && saved == null;
        save.setMessage(label(saving ? "plate.saving" : saved != null ? "plate.saved" : "plate.save"));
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
        failed = false;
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
        failed = error != null;
        if (failed) {
            LogUtils.getLogger().warn("Cannot save copper plate", error);
            caption = label("plate.failed");
        } else {
            saved = file;
            caption = label("plate.file", file.getFileName().toString());
        }
        if (minecraft.gui.screen() == this) {
            updateButton();
            triggerImmediateNarration(true);
        } else {
            SystemToast.addOrUpdate(minecraft.gui.toastManager(), RESULT, title, caption);
        }
    }

    @Override
    public Component getNarrationMessage() {
        return title.copy().append(CommonComponents.SPACE).append(remaining)
                .append(CommonComponents.SPACE).append(blank == null ? caption : blank);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (fromWorld && (minecraft.level == null || minecraft.player == null || !minecraft.player.isAlive())) {
            onClose();
        }
    }

    @Override
    public void removed() {
        if (print != null) {
            minecraft.getTextureManager().release(IMAGE);
            print = null;
        }
        super.removed();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        g.fillGradient(0, 0, width, height, 0xFF30231E, 0xFF161617);
    }

    private FormattedCharSequence fit(Component message, int limit) {
        return font.width(message) <= limit ? message.getVisualOrderText()
                : ComponentRenderUtils.clipText(message, font, limit);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        int right = width - 10 - font.width(remaining);
        g.text(font, fit(title, right - 18), 10, 7, COPPER, false);
        g.text(font, remaining, right, 7, PAPER, false);
        g.fill(8, 19, width - 8, 20, 0x706C4933);

        // Fit whole 8:5 prints in GUI pixels, leaving a fixed header and button area.
        int scale = Math.clamp(Math.min((width - 32) / 8, (height - 80) / 5), 1, 96);
        int w = 8 * scale, h = 5 * scale, x = (width - w) / 2, y = 28 + (height - 80 - h) / 2;
        g.fill(x - 6, y - 5, x + w + 6, y + h + 7, 0xB0000000);
        g.fillGradient(x - 5, y - 5, x + w + 5, y + h + 5, 0xFFD69259, 0xFF855035);
        g.outline(x - 4, y - 4, w + 8, h + 8, 0xFF422819);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF241A14);
        if (print != null) {
            g.blit(IMAGE, x, y, x + w, y + h, 0, 1, 0, 1);
        } else {
            g.centeredText(font, fit(blank, w - 8), width / 2, y + h / 2 - 5, PAPER);
        }
        g.centeredText(font, fit(caption, width - 16), width / 2, height - 42,
                failed ? 0xFFFF9285 : saved != null ? 0xFFA0E5B7 : PAPER);
        super.extractRenderState(g, mouseX, mouseY, tick);
    }
}
