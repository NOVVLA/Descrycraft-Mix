package dev.descrycraft.descrycraft.registry;

import dev.descrycraft.descrycraft.camera.FieldCamera;
import dev.descrycraft.descrycraft.camera.FieldCameraBlock;
import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.power.PoweredBlock;
import dev.descrycraft.descrycraft.block.ModuleWorkbenchBlock;
import dev.descrycraft.descrycraft.block.LaunchBox;
import dev.descrycraft.descrycraft.block.LaunchBoxBlock;
import dev.descrycraft.descrycraft.block.LivensBlock;
import dev.descrycraft.descrycraft.block.LivensRack;
import dev.descrycraft.descrycraft.block.FlashBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Descrycraft.MOD_ID);
    public static final DeferredBlock<LivensBlock> LIVENS = BLOCKS.registerBlock("livens_rack", LivensBlock::new,
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3, 6)
                    .noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.IMMOVEABLE).requiresCorrectToolForDrops());
    public static final DeferredBlock<FlashBlock> FLASH = BLOCKS.registerBlock("signal_flash", FlashBlock::new,
            () -> BlockBehaviour.Properties.of().noCollision().noOcclusion().replaceable().noLootTable()
                    .lightLevel(state -> 14).pushReaction(PushReaction.POPPED));

    public static final DeferredBlock<ModuleWorkbenchBlock> SERVER =
            BLOCKS.registerBlock("server", p -> new ModuleWorkbenchBlock(p, true), () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(3.5F, 6).requiresCorrectToolForDrops().sound(SoundType.METAL));

    /** The bench the drone is opened up on. Metal, and heavy enough to need a pickaxe. */
    public static final DeferredBlock<ModuleWorkbenchBlock> MODULE_WORKBENCH =
            BLOCKS.registerBlock("module_workbench", ModuleWorkbenchBlock::new, () ->
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.5F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL));

    public static final DeferredBlock<LaunchBoxBlock> LAUNCH_BOX =
            BLOCKS.registerBlock("launch_box", LaunchBoxBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(3.5F, 6).sound(SoundType.METAL)
                    .pushReaction(PushReaction.IMMOVEABLE).requiresCorrectToolForDrops());

    public static final DeferredBlock<FieldCameraBlock> COPPER_CAMERA =
            BLOCKS.registerBlock("copper_camera", p -> new FieldCameraBlock(p, true), () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BROWN).strength(0.4F).noOcclusion().sound(SoundType.COPPER)
                    .pushReaction(PushReaction.POPPED));
    public static final DeferredBlock<FieldCameraBlock> FIELD_CAMERA =
            BLOCKS.registerBlock("field_camera", p -> new FieldCameraBlock(p, false), () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(2.5F).sound(SoundType.METAL).pushReaction(PushReaction.IMMOVEABLE));

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Descrycraft.MOD_ID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PoweredBlock>> POWER_ENTITY =
            BLOCK_ENTITIES.register("power_buffer", () -> new BlockEntityType<>(PoweredBlock::new, true,
                    MODULE_WORKBENCH.get(), SERVER.get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LaunchBox>> LAUNCH_ENTITY =
            BLOCK_ENTITIES.register("launch_box", () -> new BlockEntityType<>(LaunchBox::new, true, LAUNCH_BOX.get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LivensRack>> LIVENS_ENTITY =
            BLOCK_ENTITIES.register("livens_rack", () -> new BlockEntityType<>(LivensRack::new, true, LIVENS.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FieldCamera>> CAMERA_ENTITY =
            BLOCK_ENTITIES.register("field_camera", () -> new BlockEntityType<>(FieldCamera::new, true,
                    COPPER_CAMERA.get(), FIELD_CAMERA.get()));

    private ModBlocks() {
    }
}
