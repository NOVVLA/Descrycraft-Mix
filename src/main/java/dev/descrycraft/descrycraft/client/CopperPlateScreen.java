package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;

/** A read-only view of the player's existing copper print. No live scene or server connection. */
final class CopperPlateScreen extends CopperExportScreen {
    private final Plate plate;
    private Button album;

    CopperPlateScreen(Plate plate) {
        super("copper", "copper_print", PlateFiles::save);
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
        addSaveButton(3);
        album = action(1, label("plate.album"), b -> CopperAlbumScreen.openAlbum(minecraft));
        album.setTooltip(Tooltip.create(label("plate.album.tip", PlateFiles.FOLDER)));
        action(2, CommonComponents.GUI_DONE, b -> onClose());
        updateButtons();
    }

    @Override
    protected void updateButtons() {
        super.updateButtons();
        album.active = !saving;
    }
}
