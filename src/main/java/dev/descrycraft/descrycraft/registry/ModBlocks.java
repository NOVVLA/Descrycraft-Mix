package dev.descrycraft.descrycraft.registry;

import dev.descrycraft.descrycraft.camera.FieldCamera;
import dev.descrycraft.descrycraft.camera.FieldCameraBlock;
import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.block.ModuleWorkbenchBlock;
import dev.descrycraft.descrycraft.block.LaunchBox;
import dev.descrycraft.descrycraft.block.LaunchBoxBlock;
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
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LaunchBox>> LAUNCH_ENTITY =
            BLOCK_ENTITIES.register("launch_box", () -> new BlockEntityType<>(LaunchBox::new, true, LAUNCH_BOX.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FieldCamera>> CAMERA_ENTITY =
            BLOCK_ENTITIES.register("field_camera", () -> new BlockEntityType<>(FieldCamera::new, true,
                    COPPER_CAMERA.get(), FIELD_CAMERA.get()));

    private ModBlocks() {
    }
}
