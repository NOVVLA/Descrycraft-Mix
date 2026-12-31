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
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Read-only local album. Only the selected page is decoded or uploaded. */
final class CopperAlbumScreen extends CopperPrintScreen {
    private enum Section {
        PRINTS("plate.album", "copper_album"),
        PICKER("collage.pick", "copper_picker"),
        SAVED("collage.library", "copper_saved");

        final String title;
        final String texture;

        Section(String title, String texture) {
            this.title = title;
            this.texture = texture;
        }
    }

    private final Section section;
    private final boolean pause;
    private final CopperCollage.@Nullable Selection picks;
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
    private Button collage;
    private Button zoom;

    private CopperAlbumScreen(Section section, boolean pause) {
        super(section.title, section.texture);
        this.section = section;
        this.pause = pause;
        picks = section == Section.PICKER ? new CopperCollage.Selection() : null;
    }

    static void openAlbum(Minecraft minecraft) {
        // NeoForge pops this layer on Back/Escape. Leave the settings draft or developed
        // plate intact underneath it, including through resizes. Each owns its own texture.
        var parent = minecraft.gui.screen();
        if (parent != null) {
            minecraft.gui.pushScreenLayer(new CopperAlbumScreen(Section.PRINTS, parent.isPauseScreen()));
        } else {
            // The optional key opens a top-level menu. Escape returns straight to the game.
            minecraft.gui.setScreen(new CopperAlbumScreen(Section.PRINTS, true));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return pause;
    }

    @Override
    protected int headerRadius() {
        return switch (section) {
            case PRINTS -> 76;
            case PICKER -> 46;
            case SAVED -> 0;
        };
    }

    @Override
    protected void init() {
        if (section == Section.SAVED) {
            previous = action(0, 4, label("plate.album.previous"), b -> turn(-1));
            addZoom(1, 4);
            next = action(2, 4, label("plate.album.next"), b -> turn(1));
            action(3, 4, CommonComponents.GUI_BACK, b -> onClose());
        } else {
            initPrints();
        }
        var tip = Tooltip.create(label("plate.album.navigation"));
        previous.setTooltip(tip);
        next.setTooltip(tip);
        updateButtons();
        if (started) return;
        started = true;
        if (picks != null) {
            show(index, true);
            return;
        }
        Path game = minecraft.gameDirectory.toPath();
        boolean saved = section == Section.SAVED;
        read(() -> saved ? PlateFiles.listCollages(game) : PlateFiles.list(game), files -> {
            pages = files;
            if (files.isEmpty()) {
                placeholder = label(saved ? "collage.library.empty" : "plate.album.empty");
                caption = label(saved ? "collage.library.hint" : "plate.album.hint");
            } else {
                show(0, false);
            }
        });
    }

    private void initPrints() {
        int left = width / 2 - headerRadius();
        collage = addRenderableWidget(Button.builder(label(picks == null ? "collage.create" : "collage.preview"),
                b -> openCollage()).bounds(left, 2, picks == null ? 80 : 92, 16).build());
        collage.setTooltip(Tooltip.create(label("collage.create.tip")));
        if (picks == null) {
            // A player may have kept only the exported collages, so this is always available.
            var saved = addRenderableWidget(Button.builder(label("collage.library"),
                    b -> minecraft.gui.pushScreenLayer(new CopperAlbumScreen(Section.SAVED, pause)))
                    .bounds(left + 84, 2, 68, 16).build());
            saved.setTooltip(Tooltip.create(label("collage.library.tip")));
        }
        var layout = CopperSheet.Layout.fit(width, height);
        for (int i = 0; i < thumbnails.length; i++) {
            thumbnails[i] = addRenderableWidget(new Thumbnail(i, layout));
        }
        int columns = picks == null ? 5 : 4;
        previous = action(0, columns, label("plate.album.previous"), b -> turn(-1));
        mode = action(1, columns, label("plate.album.grid"), b -> {
            if (picks == null) show(index, !overview);
            else {
                picks.clear();
                updateButtons();
            }
        });
        if (picks == null) addZoom(2, columns);
        next = action(columns - 2, columns, label("plate.album.next"), b -> turn(1));
        action(columns - 1, columns, picks == null ? CommonComponents.GUI_BACK : CommonComponents.GUI_CANCEL,
                b -> onClose());
    }

    private void addZoom(int column, int columns) {
        zoom = action(column, columns, label("detail.open"), b -> {
            if (!overview && print != null) minecraft.gui.pushScreenLayer(new CopperDetailScreen(this));
        });
        zoom.setTooltip(Tooltip.create(label("detail.tip")));
    }

    private void openCollage() {
        if (picks == null) {
            var picker = new CopperAlbumScreen(Section.PICKER, pause);
            picker.pages = pages;
            picker.index = index;
            minecraft.gui.pushScreenLayer(picker);
        } else if (picks.ready()) {
            minecraft.gui.pushScreenLayer(new CopperCollageScreen(picks, pause, this::updateButtons));
        }
    }

    private void updateButtons() {
        int start = overview ? CopperSheet.start(index) : index;
        previous.active = !loading && start > 0;
        next.active = !loading && start + (overview ? CopperSheet.COUNT : 1) < pages.size();
        if (picks == null) zoom.active = !loading && !overview && print != null;
        if (section == Section.SAVED) return;
        if (picks == null) {
            mode.active = !loading && !pages.isEmpty();
            mode.setMessage(label(overview ? "plate.album.single" : "plate.album.grid"));
            collage.active = !loading && pages.size() >= CopperCollage.MIN;
        } else {
            mode.active = !loading && picks.count() > 0;
            mode.setMessage(label("collage.clear"));
            collage.active = !loading && picks.ready();
            caption = label("collage.count", picks.count(), CopperCollage.MAX);
        }
        for (int i = 0; i < thumbnails.length; i++) {
            var tile = thumbnails[i];
            tile.visible = overview && print != null && start + i < pages.size();
            if (tile.visible) tile.bind(start + i, (readable & (1 << i)) != 0);
        }
    }

    private void select(int slot) {
        int page = CopperSheet.start(index) + slot;
        if (picks == null) {
            show(page, false);
        } else {
            picks.toggle(pages.get(page));
            updateButtons();
            triggerImmediateNarration(true);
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
            if (section == Section.SAVED) {
                read(() -> PlateFiles.loadCollage(file), c -> upload(c.pixels(), c.width(), c.height()));
            } else {
                read(() -> PlateFiles.load(file), pixels -> upload(pixels, PlateFiles.WIDTH, PlateFiles.HEIGHT));
            }
        }
        return true;
    }

    @Override
    protected void extractPrint(GuiGraphicsExtractor g) {
        if (section == Section.SAVED && print != null) extractCollage(g);
        else if (!overview || print == null) super.extractPrint(g);
    }

    private final class Thumbnail extends Button {
        private final int slot;
        private boolean available;
        private int order;
        private Component summary;

        Thumbnail(int slot, CopperSheet.Layout layout) {
            super(layout.x(slot), layout.y(slot), layout.width(), layout.height(), Component.empty(),
                    b -> select(slot), DEFAULT_NARRATION);
            this.slot = slot;
        }

        void bind(int page, boolean available) {
            this.available = available;
            Path path = pages.get(page);
            order = picks == null ? 0 : picks.order(path);
            boolean full = picks != null && order == 0 && picks.count() == CopperCollage.MAX;
            // An earlier selection may since have disappeared. Allow it to be deselected.
            active = picks == null || order > 0 || (available && !full);
            String file = path.getFileName().toString();
            var description = Component.literal(file);
            if (!available) description.append(" ").append(label("plate.album.unreadable"));
            if (order > 0) description.append(" ").append(label("collage.order", order));
            if (full) description.append(" ").append(label("collage.full"));
            setMessage(description);
            setTooltip(Tooltip.create(description));
            // PlateFiles only lists names in copper-YYYYMMDD-HHMMSS[-N].png format.
            summary = available ? Component.literal(file.substring(11, 13) + "-" + file.substring(13, 15)
                    + " " + file.substring(16, 18) + ":" + file.substring(18, 20)) : label("plate.album.missing");
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            int x = getX(), y = getY();
            boolean selected = picks == null ? slot == index % CopperSheet.COUNT : order > 0;
            g.fill(x, y, x + width, y + height, 0xFF181313);
            g.outline(x, y, width, height, isHoveredOrFocused() ? 0xFFFFFFFF : selected ? 0xFFEFA76F : 0xFF795440);
            if (available) {
                int col = slot % CopperSheet.COLUMNS;
                int row = slot / CopperSheet.COLUMNS;
                g.blit(image, x + 4, y + 4, x + width - 4, y + height - 16,
                        (float) col / CopperSheet.COLUMNS, (col + 1F) / CopperSheet.COLUMNS,
                        (float) row / CopperSheet.ROWS, (row + 1F) / CopperSheet.ROWS);
                if (!active) g.fill(x + 4, y + 4, x + width - 4, y + height - 16, 0x88000000);
            }
            if (order > 0) {
                g.fill(x + 3, y + 3, x + 19, y + 18, 0xFF361C11);
                g.outline(x + 3, y + 3, 16, 15, 0xFFFFB87F);
                g.centeredText(font, String.valueOf(order), x + 11, y + 6, PAPER);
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
                placeholder = label(pages.isEmpty() ? "plate.album.unavailable"
                        : section == Section.SAVED ? "collage.library.unreadable" : "plate.album.unreadable");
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
