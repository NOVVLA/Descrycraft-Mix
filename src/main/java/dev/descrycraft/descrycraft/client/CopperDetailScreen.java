package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;

/** A closer look at a saved PNG. The album underneath owns the texture for the entire visit. */
final class CopperDetailScreen extends CopperPrintScreen {
    private static final int LEFT = 8, TOP = 24;
    private final CopperZoom view;
    private final boolean pause;
    private final int previewWidth;
    private Button smaller;
    private Button larger;
    private Button fit;
    private boolean panning;

    CopperDetailScreen(CopperAlbumScreen album) {
        // Borrow the registered image id only. Do not keep or release the album's DynamicTexture.
        super("detail.title", album.image);
        pause = album.isPauseScreen();
        var raster = album.print.getPixels();
        view = new CopperZoom(raster.getWidth(), raster.getHeight());
        previewWidth = Math.round(14F * raster.getWidth() / raster.getHeight());
        placeholder = caption = label("detail.hint");
    }

    @Override
    public boolean isPauseScreen() {
        return pause;
    }

    @Override
    protected int headerRadius() {
        return previewWidth / 2 + 4;
    }

    @Override
    protected void init() {
        panning = false;
        view.resize(width - 2 * LEFT, height - TOP - 48);
        smaller = action(0, 4, label("detail.out"), b -> zoom(-1));
        fit = action(1, 4, label("detail.fit"), b -> fitPage());
        larger = action(2, 4, label("detail.in"), b -> zoom(1));
        action(3, 4, CommonComponents.GUI_BACK, b -> onClose());
        updateScale();
    }

    private void updateScale() {
        smaller.active = fit.active = view.canZoomOut();
        larger.active = view.canZoomIn();
        detail = label("detail.scale", view.percent());
    }

    private void zoom(int by) {
        view.zoom(by);
        updateScale();
    }

    private void fitPage() {
        view.fit();
        updateScale();
    }

    @Override
    protected void extractPrint(GuiGraphicsExtractor g) {
        var c = view.crop();
        int x = LEFT + c.x(), y = TOP + c.y();
        g.outline(x - 1, y - 1, c.width() + 2, c.height() + 2, 0xFFAA734B);
        g.blit(image, x, y, x + c.width(), y + c.height(), c.u0(), c.u1(), c.v0(), c.v1());
        // A small copy of the whole print shows which part is currently visible.
        int left = (width - previewWidth) / 2;
        g.blit(image, left, 3, left + previewWidth, 17, 0, 1, 0, 1);
        g.fill(left, 3, left + previewWidth, 17, 0x80000000);
        int start = Math.round(c.u0() * previewWidth), top = Math.round(c.v0() * 14);
        g.outline(left + start, 3 + top, Math.round(c.u1() * previewWidth) - start,
                Math.round(c.v1() * 14) - top, PAPER);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy == 0 || !view.crop().contains(x - LEFT, y - TOP)) return false;
        view.zoom(dy > 0 ? 1 : -1, x - LEFT, y - TOP);
        updateScale();
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && view.crop().contains(event.x() - LEFT, event.y() - TOP)) {
            clearFocus();
            panning = true;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (panning && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            view.pan(-dx, -dy);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (panning && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            panning = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_ADD, InputConstants.KEY_EQUALS -> zoom(1);
            case InputConstants.KEY_MINUS -> zoom(-1);
            case InputConstants.KEY_HOME -> fitPage();
            case InputConstants.KEY_LEFT -> view.pan(-24, 0);
            case InputConstants.KEY_RIGHT -> view.pan(24, 0);
            case InputConstants.KEY_UP -> view.pan(0, -24);
            case InputConstants.KEY_DOWN -> view.pan(0, 24);
            default -> { return super.keyPressed(event); }
        }
        return true;
    }
}
