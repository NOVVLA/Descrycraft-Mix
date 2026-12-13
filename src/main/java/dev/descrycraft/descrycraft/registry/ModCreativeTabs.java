package dev.descrycraft.descrycraft.registry;

import dev.descrycraft.descrycraft.Descrycraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Descrycraft.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.descrycraft"))
                    .icon(() -> new ItemStack(ModItems.RECON_DRONE.get()))
                    .displayItems((params, output) -> {
                        // Bench first, then parts, then what they build, then what plugs into it:
                        // the tab reads top to bottom as the order you actually need things in.
                        output.accept(ModItems.MODULE_WORKBENCH.get());
                        output.accept(ModItems.SERVER.get());
                        output.accept(ModItems.COMPUTE_MODULE.get());
                        output.accept(ModItems.DRONE_CHASSIS.get());
                        output.accept(ModItems.DRONE_PROPELLER.get());
                        output.accept(ModItems.RECON_DRONE.get());
                        output.accept(ModItems.ATTACK_DRONE.get());
                        output.accept(ModItems.HIGH_EXPLOSIVE.get());
                        output.accept(ModItems.SMOKE.get());
                        output.accept(ModItems.RECON_BOOST_MODULE.get());
                        output.accept(ModItems.CONTAINER_MARKER_MODULE.get());
                        output.accept(ModItems.ALERT_RADAR_MODULE.get());
                        output.accept(ModItems.SIGNAL_MODULE_MK1.get());
                        output.accept(ModItems.SIGNAL_MODULE_MK2.get());
                        output.accept(ModItems.SPEED_MODULE.get());
                        output.accept(ModItems.BROADCAST_MODULE.get());
                        output.accept(ModItems.JET_MODULE.get());
                        output.accept(ModItems.FOLLOW_MODULE.get());
                        output.accept(ModItems.GIMBAL_MODULE.get());
                        output.accept(ModItems.REMOTE.get());
                        output.accept(ModItems.PERISCOPE.get());
                        output.accept(ModItems.FLIGHT_GOGGLES.get());
                        output.accept(ModItems.COPPER_CAMERA.get());
                        output.accept(ModItems.FIELD_CAMERA.get());
                        output.accept(ModItems.LAUNCH_BOX.get());
                        output.accept(ModItems.LIVENS.get());
                        output.accept(ModItems.PATROL.get());
                        output.accept(ModItems.BAYONET.get());
                        output.accept(ModItems.AMMO.get());
                        output.accept(ModItems.SURVEY.get());
                        output.accept(ModItems.GAUSSIAN_MODULE.get());
                        output.accept(ModItems.LURE_MODULE.get());
                        output.accept(ModItems.SLING.get());
                        output.accept(ModItems.COPPER_BATTERY.get());
                        output.accept(ModItems.GRAPHITE_ELECTRODE.get());
                        output.accept(ModItems.GRAPHITE_BATTERY.get());
                    })
                    .build());

    private ModCreativeTabs() {
    }
}
