package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.*;

/** Optional in-game check in a fresh, isolated flat world. Never opens an existing save. */
final class CopperItemProbe {
    private final Minecraft mc;
    private final Plate fixture = CopperPlateProbe.plate(CopperPlateProbe.landscape());
    private final AlbumShortcutProbe shortcut = new AlbumShortcutProbe();
    private CompletableFuture<Void> delivered;
    private CopperPlateScreen viewer;
    private int step;

    CopperItemProbe(Minecraft minecraft) {
        mc = minecraft;
    }

    void start(Screen parent) throws IOException {
        require(parent instanceof TitleScreen && mc.level == null, "Expected title before world check");
        var saves = Files.createDirectories(mc.getLevelSource().getBaseDir());
        require(saves.toRealPath().getParent().equals(mc.gameDirectory.toPath().toRealPath()),
                "Expected saves inside isolated check directory");
        String id = "copper-test-" + UUID.randomUUID();
        Files.createDirectory(saves.resolve(id));
        var settings = new LevelSettings("Descrycraft copper check", GameType.CREATIVE,
                LevelSettings.DifficultySettings.DEFAULT, false, WorldDataConfiguration.DEFAULT)
                .withDifficulty(Difficulty.PEACEFUL);
        mc.options.renderDistance().set(3);
        mc.options.simulationDistance().set(5);
        mc.options.tutorialStep = TutorialSteps.NONE;
        System.out.println("CLIENT-CHECK opening new flat world " + id);
        mc.createWorldOpenFlows().createFreshLevel(id, settings, new WorldOptions(12345L, false, false),
                WorldPresets::createTestWorldDimensions, parent);
    }

    boolean advance() throws IOException {
        if (!shortcut.advance(mc)) return false;
        switch (step) {
            case 0 -> {
                if (mc.player == null || mc.gameMode == null || mc.gui.screen() != null) return false;
                var server = mc.getSingleplayerServer();
                require(server != null && !server.isPublished(), "Expected a local-only world");
                CopperPrintProbe.run(mc);
                var playerId = mc.player.getUUID();
                delivered = CompletableFuture.runAsync(() -> {
                    var player = server.getPlayerList().getPlayer(playerId);
                    require(player != null && player.getMainHandItem().isEmpty(), "Expected an empty test hand");
                    var camera = new ItemStack(ModItems.COPPER_CAMERA.get());
                    camera.set(ModDataComponents.PLATE.get(), fixture);
                    player.setItemInHand(InteractionHand.MAIN_HAND, camera);
                }, server);
                System.out.println("CLIENT-CHECK sending copper fixture to the local player");
            }
            case 1 -> {
                if (!delivered.isDone()) return false;
                delivered.join();
                var stack = mc.player.getMainHandItem();
                if (stack.isEmpty()) return false;
                require(stack.is(ModItems.COPPER_CAMERA.get()) && fixture.equals(stack.get(ModDataComponents.PLATE.get())),
                        "Inventory did not receive the original copper plate");
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            }
            case 2 -> {
                require(mc.gui.screen() instanceof CopperPlateScreen, "Using the held item did not open the viewer");
                viewer = (CopperPlateScreen) mc.gui.screen();
                require(widget(mc.gui.screen(), Component.translatable("camera.descrycraft.plate.save")).active,
                        "Expired plate could not be saved");
                capture(mc, "plate-in-world.png");
            }
            case 3 -> {
                click(mc.gui.screen(), Component.translatable("camera.descrycraft.plate.save"));
            }
            case 4 -> {
                if (!mc.gui.screen().getNarrationMessage().getString().endsWith(".png")) return false;
                click(mc.gui.screen(), Component.translatable("camera.descrycraft.plate.album"));
            }
            case 5 -> {
                require(mc.gui.screen() instanceof CopperAlbumScreen && !mc.gui.screen().isPauseScreen(),
                        "The in-world album did not open without pausing");
                require(viewer.print != null && !viewer.print.getPixels().isClosed(), "Album discarded the held print");
                if (!mc.gui.screen().getNarrationMessage().getString().endsWith(".png")) return false;
                capture(mc, "album-in-world.png");
            }
            case 6 -> {
                click(mc.gui.screen(), CommonComponents.GUI_BACK);
                require(mc.gui.screen() == viewer && viewer.print != null, "Album lost the held plate");
                require(!widget(mc.gui.screen(), Component.translatable("camera.descrycraft.plate.saved")).active,
                        "Returning to a saved plate allowed an accidental second save");
                click(mc.gui.screen(), CommonComponents.GUI_DONE);
                require(viewer.print == null, "Leaving the viewer retained the held print");
                require(mc.gui.screen() == null && fixture.equals(mc.player.getMainHandItem().get(ModDataComponents.PLATE.get())),
                        "Inspecting changed the item");
                step++;
                mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
                return false;
            }
            case 7 -> {
                if (mc.level != null || mc.getSingleplayerServer() != null || !(mc.gui.screen() instanceof TitleScreen)) {
                    return false;
                }
                System.out.println("CLIENT-CHECK held item, save, album and clean return to title passed");
                return true;
            }
            default -> throw new AssertionError("Unexpected item check step");
        }
        step++;
        return false;
    }
}
