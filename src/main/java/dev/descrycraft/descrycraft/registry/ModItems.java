package dev.descrycraft.descrycraft.registry;

import dev.descrycraft.descrycraft.item.CopperCameraItem;
import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.BatteryItem;
import dev.descrycraft.descrycraft.item.PeriscopeItem;
import dev.descrycraft.descrycraft.item.RemoteItem;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.item.DroneModuleItem;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Descrycraft.MOD_ID);
    public static final DeferredItem<BlockItem> LIVENS = ITEMS.registerSimpleBlockItem("livens_rack", ModBlocks.LIVENS);
    public static final DeferredItem<PatrolItem> PATROL = ITEMS.registerItem("patrol_rifle", PatrolItem::new,
            () -> new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> AMMO = ITEMS.registerSimpleItem("committee_ammo");
    public static final DeferredItem<Item> BAYONET = ITEMS.registerSimpleItem("s22_bayonet",
            () -> new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> SERVER = ITEMS.registerSimpleBlockItem("server", ModBlocks.SERVER);
    public static final DeferredItem<DroneModuleItem> COMPUTE_MODULE = ITEMS.registerItem("compute_module",
            p -> new DroneModuleItem(p, DroneModules.COMPUTE, 0), () -> new Item.Properties().stacksTo(1));

    public static final DeferredItem<CopperCameraItem> COPPER_CAMERA = ITEMS.registerItem("copper_camera",
            p -> new CopperCameraItem(ModBlocks.COPPER_CAMERA.get(), p), () -> new Item.Properties().stacksTo(1).useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> FIELD_CAMERA =
            ITEMS.registerSimpleBlockItem("field_camera", ModBlocks.FIELD_CAMERA);

    public static final DeferredItem<BlockItem> LAUNCH_BOX =
            ITEMS.registerSimpleBlockItem("launch_box", ModBlocks.LAUNCH_BOX);

    /** The bench the drone is opened up on. Four iron ingots and a redstone dust. */
    public static final DeferredItem<BlockItem> MODULE_WORKBENCH =
            ITEMS.registerSimpleBlockItem("module_workbench", ModBlocks.MODULE_WORKBENCH);

    /** Airframe the drone is assembled on. One redstone block and four iron ingots. */
    public static final DeferredItem<Item> DRONE_CHASSIS = ITEMS.registerSimpleItem("drone_chassis");

    /** One rotor. The drone takes four of them. One iron ingot and two iron nuggets. */
    public static final DeferredItem<Item> DRONE_PROPELLER = ITEMS.registerSimpleItem("drone_propeller");

    public static final DeferredItem<ReconDroneItem> RECON_DRONE =
            ITEMS.registerItem("recon_drone", ReconDroneItem::new,
                    () -> new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    public static final DeferredItem<ReconDroneItem> ATTACK_DRONE =
            ITEMS.registerItem("attack_drone", ReconDroneItem::new,
                    () -> new Item.Properties().stacksTo(1).rarity(Rarity.RARE));

    // Retain registry names so old inventories load. These parts can only be recycled.
    public static final DeferredItem<Item> CUSTOMIZATION_MODULE = ITEMS.registerSimpleItem("customization_module");
    public static final DeferredItem<Item> ATTACK_MODULE = ITEMS.registerSimpleItem("attack_module");

    public static final DeferredItem<DroneModuleItem> HIGH_EXPLOSIVE =
            ITEMS.registerItem("high_explosive", properties -> new DroneModuleItem(properties,
                    DroneModules.HIGH_EXPLOSIVE, 0), () -> new Item.Properties().stacksTo(16));
    public static final DeferredItem<DroneModuleItem> SMOKE =
            ITEMS.registerItem("smoke", properties -> new DroneModuleItem(properties,
                    DroneModules.SMOKE, 0), () -> new Item.Properties().stacksTo(16));

    public static final DeferredItem<PeriscopeItem> PERISCOPE = ITEMS.registerItem("periscope",
            PeriscopeItem::new, () -> new Item.Properties().stacksTo(1));
    public static final DeferredItem<DroneModuleItem> LURE_MODULE = ITEMS.registerItem("lure_module",
            p -> new DroneModuleItem(p, DroneModules.LURE, 0), () -> new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> FLIGHT_GOGGLES = ITEMS.registerSimpleItem("flight_goggles",
            () -> new Item.Properties().stacksTo(1).equippable(net.minecraft.world.entity.EquipmentSlot.HEAD));

    public static final DeferredItem<RemoteItem> REMOTE = ITEMS.registerItem("remote", RemoteItem::new,
            () -> new Item.Properties().stacksTo(1));
    public static final DeferredItem<DroneModuleItem> SLING = ITEMS.registerItem("sling",
            p -> new DroneModuleItem(p, DroneModules.SLING, 0), () -> new Item.Properties().stacksTo(16));
    public static final DeferredItem<DroneModuleItem> SURVEY = ITEMS.registerItem("survey",
            p -> new DroneModuleItem(p, DroneModules.SURVEY, 0), () -> new Item.Properties().stacksTo(16));
    public static final DeferredItem<DroneModuleItem> GAUSSIAN_MODULE = ITEMS.registerItem("gaussian_module",
            p -> new DroneModuleItem(p, DroneModules.GAUSSIAN, DroneModules.SURVEY), () -> new Item.Properties().stacksTo(16));

    public static final DeferredItem<DroneModuleItem> GIMBAL_MODULE =
            ITEMS.registerItem("gimbal_module", properties -> new DroneModuleItem(properties,
                    DroneModules.GIMBAL, 0), () -> new Item.Properties().stacksTo(16));

    /**
     * Signal booster, first tier: thirty-two more blocks of leash.
     *
     * <p>The second tier gates on the first rather than on the fitting bay alone, which is the
     * whole point of having two items instead of one: you cannot skip straight to the long range.
     */
    public static final DeferredItem<DroneModuleItem> SIGNAL_MODULE_MK1 =
            ITEMS.registerItem("signal_module_mk1", properties -> new DroneModuleItem(properties,
                    DroneModules.SIGNAL_MK1, 0), () -> new Item.Properties().stacksTo(16));

    public static final DeferredItem<DroneModuleItem> SIGNAL_MODULE_MK2 =
            ITEMS.registerItem("signal_module_mk2", properties -> new DroneModuleItem(properties,
                    DroneModules.SIGNAL_MK2, DroneModules.SIGNAL_MK1), () -> new Item.Properties().stacksTo(16));

    public static final DeferredItem<DroneModuleItem> BROADCAST_MODULE =
            ITEMS.registerItem("broadcast_module", p -> new DroneModuleItem(p, DroneModules.BROADCAST, 0),
                    () -> new Item.Properties().stacksTo(16));
    public static final DeferredItem<DroneModuleItem> JET_MODULE =
            ITEMS.registerItem("jet_module", p -> new DroneModuleItem(p, DroneModules.JET, 0),
                    () -> new Item.Properties().durability(DroneModules.JET_LIFE));

    /** Governor removal: the cruise ceiling stops being the airframe's limit. */
    public static final DeferredItem<DroneModuleItem> SPEED_MODULE =
            ITEMS.registerItem("speed_module", properties -> new DroneModuleItem(properties,
                    DroneModules.SPEED, 0), () -> new Item.Properties().stacksTo(16));

    public static final DeferredItem<DroneModuleItem> RECON_BOOST_MODULE =
            ITEMS.registerItem("recon_boost_module", properties -> new DroneModuleItem(properties,
                    DroneModules.RECON_BOOST, 0), () -> new Item.Properties().stacksTo(16));

    /** Container scanner: chests, barrels and the like, marked on the owner's screen. */
    public static final DeferredItem<DroneModuleItem> CONTAINER_MARKER_MODULE =
            ITEMS.registerItem("container_marker_module", properties -> new DroneModuleItem(properties,
                    DroneModules.CONTAINER_MARKER,
                    0), () -> new Item.Properties().stacksTo(16));

    /** Radar: hostiles show amber, players red. */
    public static final DeferredItem<DroneModuleItem> ALERT_RADAR_MODULE =
            ITEMS.registerItem("alert_radar_module", properties -> new DroneModuleItem(properties,
                    DroneModules.ALERT_RADAR,
                    0), () -> new Item.Properties().stacksTo(16));

    public static final DeferredItem<DroneModuleItem> FOLLOW_MODULE =
            ITEMS.registerItem("follow_module", properties -> new DroneModuleItem(properties,
                    DroneModules.FOLLOW, 0), () -> new Item.Properties().stacksTo(16));

    /**
     * The cheap pack: a quarter of a full charge, so a quarter of the flight time.
     *
     * <p>Stackable while fresh - an absent charge component is what makes that work, since two
     * packs that both carry an explicit "full" marker would refuse to merge.
     */
    public static final DeferredItem<BatteryItem> COPPER_BATTERY =
            ITEMS.registerItem("copper_battery", properties -> new BatteryItem(properties, BatteryItem.COPPER_CAPACITY),
                    () -> new Item.Properties().stacksTo(16));

    /**
     * Half of the graphite pack, and useless on its own - the recipe for the pack needs two of
     * them, which is what makes it a prerequisite rather than an ingredient you might skip.
     */
    public static final DeferredItem<Item> GRAPHITE_ELECTRODE = ITEMS.registerSimpleItem("graphite_electrode");

    public static final DeferredItem<BatteryItem> GRAPHITE_BATTERY =
            ITEMS.registerItem("graphite_battery", properties -> new BatteryItem(properties, BatteryItem.GRAPHITE_CAPACITY),
                    () -> new Item.Properties().stacksTo(16));

    private ModItems() {
    }
}
