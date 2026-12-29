package dev.descrycraft.aiming;

import dev.descrycraft.aiming.block.AmmoSupplyBlock;
import dev.descrycraft.aiming.block.AmmoSupplyEntity;
import dev.descrycraft.aiming.block.MG15Block;
import dev.descrycraft.aiming.block.MG15Entity;
import dev.descrycraft.aiming.item.AssaultDrumItem;
import dev.descrycraft.aiming.item.LightMG15Item;
import dev.descrycraft.aiming.item.MG15AmmoBeltItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ObservationAiming.ID)
public final class ObservationAiming {
    public static final String ID = "descryaiming";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredBlock<MG15Block> MG15 = BLOCKS.registerBlock("mg15n_a_trench", MG15Block::new, () ->
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3, 6).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<AmmoSupplyBlock> AMMO_BOX = BLOCKS.registerBlock("mg15_ammo_box",
            p -> new AmmoSupplyBlock(p, AmmoSupplyEntity.CRATE_CAPACITY), () ->
                    net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                            .strength(2.5F, 6).noOcclusion().sound(SoundType.METAL));
    public static final DeferredBlock<AmmoSupplyBlock> LOOSE_BELT = BLOCKS.registerBlock("mg15_loose_belt",
            p -> new AmmoSupplyBlock(p, AmmoSupplyEntity.BELT_CAPACITY), () ->
                    net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                            .strength(0.4F).noOcclusion().sound(SoundType.CHAIN));
    public static final DeferredItem<LightMG15Item> LIGHT_MG15 = ITEMS.registerItem("mg15n_a_light",
            LightMG15Item::new, () -> new net.minecraft.world.item.Item.Properties().stacksTo(1));
    public static final DeferredItem<MG15AmmoBeltItem> AMMO_BELT = ITEMS.registerItem("mg15_100_round_belt",
            MG15AmmoBeltItem::new, () -> new net.minecraft.world.item.Item.Properties().stacksTo(16));
    public static final DeferredItem<AssaultDrumItem> ASSAULT_DRUM = ITEMS.registerItem("mg15_assault_drum",
            AssaultDrumItem::new, () -> new net.minecraft.world.item.Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> MG15_ITEM = ITEMS.registerSimpleBlockItem("mg15n_a_trench", MG15);
    public static final DeferredItem<BlockItem> AMMO_BOX_ITEM = ITEMS.registerSimpleBlockItem("mg15_ammo_box", AMMO_BOX);
    public static final DeferredItem<BlockItem> LOOSE_BELT_ITEM = ITEMS.registerSimpleBlockItem("mg15_loose_belt", LOOSE_BELT);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MG15Entity>> MG15_ENTITY =
            BLOCK_ENTITIES.register("mg15n_a_trench", () -> new BlockEntityType<>(MG15Entity::new, true, MG15.get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AmmoSupplyEntity>> AMMO_ENTITY =
            BLOCK_ENTITIES.register("mg15_ammo_supply", () -> new BlockEntityType<>(AmmoSupplyEntity::new, true,
                    AMMO_BOX.get(), LOOSE_BELT.get()));
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.descryaiming"))
                    .icon(() -> new ItemStack(LIGHT_MG15.get()))
                    .displayItems((params, output) -> {
                        output.accept(LIGHT_MG15.get());
                        output.accept(MG15_ITEM.get());
                        output.accept(AMMO_BOX_ITEM.get());
                        output.accept(LOOSE_BELT_ITEM.get());
                        output.accept(AMMO_BELT.get());
                        output.accept(ASSAULT_DRUM.get());
                    }).build());

    public ObservationAiming(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        TABS.register(bus);
        AmmoComponents.register(bus);
        bus.addListener(dev.descrycraft.aiming.server.NetworkSetup::register);
        dev.descrycraft.aiming.server.ProviderRegistration.register();
        if (net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.CLIENT)
            dev.descrycraft.aiming.client.ClientSetup.register(bus);
    }
}
