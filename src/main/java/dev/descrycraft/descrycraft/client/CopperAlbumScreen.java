package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** Read-only local album. Only the selected page is decoded or uploaded. */
final class CopperAlbumScreen extends CopperPrintScreen {
    private final boolean pause;
    private List<Path> pages = List.of();
    private int index;
    private boolean started;
    private boolean loading;
    private Button previous;
    private Button next;

    private CopperAlbumScreen(boolean pause) {
        super("plate.album", "copper_album");
        this.pause = pause;
    }

    static void openAlbum(Minecraft minecraft) {
        // NeoForge pops this layer on Back/Escape. Leave the settings draft or developed
        // plate intact underneath it, including through resizes. Each owns its own texture.
        var parent = minecraft.gui.screen();
        if (parent != null) minecraft.gui.pushScreenLayer(new CopperAlbumScreen(parent.isPauseScreen()));
    }

    @Override
    public boolean isPauseScreen() {
        return pause;
    }

    @Override
    protected void init() {
        previous = action(0, label("plate.album.previous"), b -> turn(-1));
        action(1, CommonComponents.GUI_BACK, b -> onClose());
        next = action(2, label("plate.album.next"), b -> turn(1));
        var tip = Tooltip.create(label("plate.album.navigation"));
        previous.setTooltip(tip);
        next.setTooltip(tip);
        updateButtons();
        if (!started) {
            started = true;
            Path game = minecraft.gameDirectory.toPath();
            read(() -> PlateFiles.list(game), files -> {
                pages = files;
                if (files.isEmpty()) {
                    placeholder = label("plate.album.empty");
                    caption = label("plate.album.hint");
                } else {
                    open(0);
                }
            });
        }
    }

    private void updateButtons() {
        previous.active = !loading && index > 0;
        next.active = !loading && index + 1 < pages.size();
    }

    private void open(int page) {
        releasePrint();
        index = page;
        Path file = pages.get(page);
        detail = label("plate.album.page", page + 1, pages.size());
        caption = Component.literal(file.getFileName().toString());
        captionColor = PAPER;
        read(() -> PlateFiles.load(file), pixels -> {
            // Create native resources only after returning to the render thread and confirming
            // that the screen is still open. No native image is owned by a pending read.
            var texture = new DynamicTexture(() -> "Descrycraft copper album", PlateFiles.WIDTH, PlateFiles.HEIGHT, false);
            var image = texture.getPixels();
            for (int i = 0; i < pixels.length; i++) {
                image.setPixel(i % PlateFiles.WIDTH, i / PlateFiles.WIDTH, pixels[i]);
            }
            texture.upload();
            showPrint(texture);
        });
    }

    @FunctionalInterface
    private interface Read<T> {
        T run() throws IOException;
    }

    private <T> void read(Read<T> job, Consumer<T> ready) {
        loading = true;
        placeholder = label("plate.album.loading");
        updateButtons();
        CompletableFuture.supplyAsync(() -> {
            try {
                return job.run();
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, Util.ioPool()).whenCompleteAsync((result, error) -> {
            if (minecraft.gui.screen() != this) return;
            loading = false;
            if (error == null) {
                ready.accept(result);
            } else {
                LogUtils.getLogger().warn("Could not read copper album page", error);
                placeholder = label(pages.isEmpty() ? "plate.album.unavailable" : "plate.album.unreadable");
                captionColor = ERROR;
            }
            updateButtons();
            if (!loading) triggerImmediateNarration(true);
        }, minecraft);
    }

    private boolean turn(int delta) {
        int dest = index + delta;
        if (loading || dest < 0 || dest >= pages.size()) return false;
        open(dest);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_PAGEUP) return turn(-1);
        if (event.key() == InputConstants.KEY_PAGEDOWN) return turn(1);
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        return dy != 0 && turn(dy > 0 ? -1 : 1);
    }
}
