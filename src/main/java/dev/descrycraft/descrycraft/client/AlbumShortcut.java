package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.Descrycraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

/** Optional, device-local shortcut. No camera, world data or network payload is needed. */
@EventBusSubscriber(modid = Descrycraft.MOD_ID, value = Dist.CLIENT)
public final class AlbumShortcut {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(DescrycraftClient.id("album"));
    private static final KeyMapping OPEN = new KeyMapping("key.descrycraft.album", KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN, CATEGORY);

    private AlbumShortcut() {}

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(OPEN);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!OPEN.consumeClick()) return;
        // Multiple presses in one tick are one request. Discard input behind menus.
        while (OPEN.consumeClick()) {}
        var mc = Minecraft.getInstance();
        if (OPEN.isUnbound() || mc.gui.screen() != null || mc.gui.overlay() != null
                || mc.level == null || mc.player == null || !mc.player.isAlive()) return;
        CopperAlbumScreen.openAlbum(mc);
    }
}
