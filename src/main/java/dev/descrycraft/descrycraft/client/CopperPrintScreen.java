package dev.descrycraft.descrycraft.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** Common frame for the held copper plate and a single page of the local album. */
abstract class CopperPrintScreen extends Screen {
    protected final Identifier image;
    private static final int COPPER = 0xFFEFA76F;
    protected static final int PAPER = 0xFFF6DEC2;
    protected static final int ERROR = 0xFFFF9285;
    private final boolean fromWorld;

    protected Component detail = Component.empty();
    protected Component placeholder = Component.empty();
    protected Component caption = Component.empty();
    protected int captionColor = PAPER;
    protected DynamicTexture print;

    CopperPrintScreen(String titleKey, String textureKey) {
        this(titleKey, DescrycraftClient.id(textureKey));
    }

    CopperPrintScreen(String titleKey, Identifier image) {
        super(label(titleKey));
        this.image = image;
        fromWorld = minecraft.level != null;
    }

    protected static Component label(String key, Object... args) {
        return Component.translatable("camera.descrycraft." + key, args);
    }

    protected final Button action(int column, Component message, Button.OnPress handler) {
        return action(column, 3, message, handler);
    }

    protected final Button action(int column, int columns, Component message, Button.OnPress handler) {
        int gaps = (columns - 1) * 4;
        int w = Math.min(120, (width - 16 - gaps) / columns);
        int left = (width - columns * w - gaps) / 2;
        return addRenderableWidget(Button.builder(message, handler)
                .bounds(left + column * (w + 4), height - 28, w, 20).build());
    }

    protected final void showPrint(DynamicTexture texture) {
        minecraft.getTextureManager().register(image, texture);
        print = texture;
    }

    // Only the active screen creates native resources, and only on the render thread.
    protected final void upload(int[] pixels, int w, int h) {
        var texture = new DynamicTexture(() -> "Descrycraft copper print", w, h, false);
        var raster = texture.getPixels();
        for (int i = 0; i < pixels.length; i++) raster.setPixel(i % w, i / w, pixels[i]);
        texture.upload();
        showPrint(texture);
    }

    @Override
    public Component getNarrationMessage() {
        return title.copy().append(CommonComponents.SPACE).append(detail)
                .append(CommonComponents.SPACE).append(print == null ? placeholder : caption);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (fromWorld && (minecraft.level == null || minecraft.player == null || !minecraft.player.isAlive())) {
            minecraft.gui.setScreen(null);
        }
    }

    protected final void releasePrint() {
        if (print != null) {
            minecraft.getTextureManager().release(image);
            print = null;
        }
    }

    @Override
    public void removed() {
        releasePrint();
        super.removed();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        g.fillGradient(0, 0, width, height, 0xFF30231E, 0xFF161617);
    }

    protected final FormattedCharSequence fit(Component message, int limit) {
        return font.width(message) <= limit ? message.getVisualOrderText()
                : ComponentRenderUtils.clipText(message, font, limit);
    }

    /** Space reserved on each side of the centre for header buttons. */
    protected int headerRadius() {
        return 0;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        int radius = headerRadius();
        int limit = radius == 0 ? width - 64 : width / 2 - radius - 14;
        var counter = fit(detail, limit);
        int right = width - 10 - font.width(counter);
        g.text(font, fit(title, radius == 0 ? right - 18 : limit), 10, 7, COPPER, false);
        g.text(font, counter, right, 7, PAPER, false);
        g.fill(8, 19, width - 8, 20, 0x706C4933);
        extractPrint(g);
        g.centeredText(font, fit(caption, width - 16), width / 2, height - 42, captionColor);
        super.extractRenderState(g, mouseX, mouseY, tick);
    }

    protected void extractPrint(GuiGraphicsExtractor g) {
        // Fit whole 8:5 prints in GUI pixels, leaving a fixed header and button area.
        int scale = Math.clamp(Math.min((width - 32) / 8, (height - 80) / 5), 1, 96);
        int w = 8 * scale, h = 5 * scale, x = (width - w) / 2, y = 28 + (height - 80 - h) / 2;
        extractFrame(g, x, y, w, h);
    }

    protected record Area(int x, int y, int width, int height) {}

    /** Share one rounded rectangle between the displayed image and its interactive panels. */
    protected final Area collageArea() {
        var pixels = print.getPixels();
        double scale = Math.min((width - 32.0) / pixels.getWidth(), (height - 80.0) / pixels.getHeight());
        int w = (int) Math.round(pixels.getWidth() * scale);
        int h = (int) Math.round(pixels.getHeight() * scale);
        return new Area((width - w) / 2, 28 + (height - 80 - h) / 2, w, h);
    }

    protected final void extractCollage(GuiGraphicsExtractor g) {
        var area = collageArea();
        extractFrame(g, area.x, area.y, area.width, area.height);
    }

    protected final void extractFrame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x - 6, y - 5, x + w + 6, y + h + 7, 0xB0000000);
        g.fillGradient(x - 5, y - 5, x + w + 5, y + h + 5, 0xFFD69259, 0xFF855035);
        g.outline(x - 4, y - 4, w + 8, h + 8, 0xFF422819);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF241A14);
        if (print != null) {
            g.blit(image, x, y, x + w, y + h, 0, 1, 0, 1);
        } else {
            g.centeredText(font, fit(placeholder, w - 8), width / 2, y + h / 2 - 5, PAPER);
        }
    }
}
