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
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
    private boolean closed;
    private boolean loading;
    private boolean overview;
    private int readable;
    private final Thumbnail[] thumbnails = new Thumbnail[CopperSheet.COUNT];
    private Button previous;
    private Button mode;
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
        var layout = CopperSheet.Layout.fit(width, height);
        for (int i = 0; i < thumbnails.length; i++) {
            thumbnails[i] = addRenderableWidget(new Thumbnail(i, layout));
        }
        previous = action(0, 4, label("plate.album.previous"), b -> turn(-1));
        mode = action(1, 4, label("plate.album.grid"), b -> show(index, !overview));
        next = action(2, 4, label("plate.album.next"), b -> turn(1));
        action(3, 4, CommonComponents.GUI_BACK, b -> onClose());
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
                    show(0, false);
                }
            });
        }
    }

    private void updateButtons() {
        int start = overview ? CopperSheet.start(index) : index;
        previous.active = !loading && start > 0;
        next.active = !loading && start + (overview ? CopperSheet.COUNT : 1) < pages.size();
        mode.active = !loading && !pages.isEmpty();
        mode.setMessage(label(overview ? "plate.album.single" : "plate.album.grid"));
        for (int i = 0; i < thumbnails.length; i++) {
            var tile = thumbnails[i];
            tile.visible = overview && print != null && start + i < pages.size();
            if (tile.visible) tile.bind(start + i, (readable & (1 << i)) != 0);
        }
    }

    private boolean show(int page, boolean grid) {
        if (loading || page < 0 || page >= pages.size()) return false;
        if (getFocused() instanceof Thumbnail) clearFocus();
        releasePrint();
        index = page;
        overview = grid;
        captionColor = PAPER;
        if (grid) {
            int start = CopperSheet.start(page);
            int end = Math.min(start + CopperSheet.COUNT, pages.size());
            detail = label("plate.album.range", start + 1, end, pages.size());
            caption = label("plate.album.select");
            var slice = pages.subList(start, end);
            read(() -> CopperSheet.load(slice), sheet -> {
                readable = sheet.readable();
                upload(sheet.pixels(), CopperSheet.WIDTH, CopperSheet.HEIGHT);
            });
        } else {
            Path file = pages.get(page);
            detail = label("plate.album.page", page + 1, pages.size());
            caption = Component.literal(file.getFileName().toString());
            read(() -> PlateFiles.load(file), pixels -> upload(pixels, PlateFiles.WIDTH, PlateFiles.HEIGHT));
        }
        return true;
    }

    // Only the active screen creates native resources, and only on the render thread.
    private void upload(int[] pixels, int w, int h) {
        var texture = new DynamicTexture(() -> "Descrycraft copper album", w, h, false);
        var raster = texture.getPixels();
        for (int i = 0; i < pixels.length; i++) raster.setPixel(i % w, i / w, pixels[i]);
        texture.upload();
        showPrint(texture);
    }

    @Override
    protected void extractPrint(GuiGraphicsExtractor g) {
        if (!overview || print == null) super.extractPrint(g);
    }

    private final class Thumbnail extends Button {
        private final int slot;
        private boolean available;
        private Component summary;

        Thumbnail(int slot, CopperSheet.Layout layout) {
            super(layout.x(slot), layout.y(slot), layout.width(), layout.height(), Component.empty(),
                    b -> show(CopperSheet.start(index) + slot, false), DEFAULT_NARRATION);
            this.slot = slot;
        }

        void bind(int page, boolean available) {
            this.available = available;
            String file = pages.get(page).getFileName().toString();
            var description = Component.literal(file);
            if (!available) description.append(" ").append(label("plate.album.unreadable"));
            setMessage(description);
            setTooltip(Tooltip.create(description));
            // PlateFiles only lists names in copper-YYYYMMDD-HHMMSS[-N].png format.
            summary = available ? Component.literal(file.substring(11, 13) + "-" + file.substring(13, 15)
                    + " " + file.substring(16, 18) + ":" + file.substring(18, 20)) : label("plate.album.missing");
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            int x = getX(), y = getY();
            boolean selected = slot == index % CopperSheet.COUNT;
            g.fill(x, y, x + width, y + height, 0xFF181313);
            g.outline(x, y, width, height, isHoveredOrFocused() ? 0xFFFFFFFF : selected ? 0xFFEFA76F : 0xFF795440);
            if (available) {
                int col = slot % CopperSheet.COLUMNS;
                int row = slot / CopperSheet.COLUMNS;
                g.blit(image, x + 4, y + 4, x + width - 4, y + height - 16,
                        (float) col / CopperSheet.COLUMNS, (col + 1F) / CopperSheet.COLUMNS,
                        (float) row / CopperSheet.ROWS, (row + 1F) / CopperSheet.ROWS);
            }
            g.centeredText(font, fit(summary, width - 6), x + width / 2,
                    available ? y + height - 12 : y + height / 2 - 4, available ? PAPER : ERROR);
        }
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
            // A temporary NeoForge layer can cover us while this read is in flight.
            // Only removal ends the lifetime of this album and its texture.
            if (closed) return;
            loading = false;
            if (error == null) {
                ready.accept(result);
            } else {
                LogUtils.getLogger().warn("Could not read copper album page", error);
                placeholder = label(pages.isEmpty() ? "plate.album.unavailable" : "plate.album.unreadable");
                captionColor = ERROR;
            }
            updateButtons();
            if (!loading && minecraft.gui.screen() == this) triggerImmediateNarration(true);
        }, minecraft);
    }

    @Override
    public void removed() {
        closed = true;
        super.removed();
    }

    private boolean turn(int delta) {
        int dest = overview ? CopperSheet.start(index) + delta * CopperSheet.COUNT : index + delta;
        return show(dest, overview);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_PAGEUP) return turn(-1);
        if (event.key() == InputConstants.KEY_PAGEDOWN) return turn(1);
        if (event.key() == InputConstants.KEY_HOME) return index != 0 && show(0, overview);
        if (event.key() == InputConstants.KEY_END) return index != pages.size() - 1 && show(pages.size() - 1, overview);
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        return dy != 0 && turn(dy > 0 ? -1 : 1);
    }
}
