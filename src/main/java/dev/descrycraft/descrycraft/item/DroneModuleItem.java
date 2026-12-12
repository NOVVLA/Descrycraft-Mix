package dev.descrycraft.descrycraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * A plug-in board for the recon drone.
 *
 * <p>Two fields carry the whole rule set. {@link #flag()} is the bit this module claims on the
 * drone's mask, and {@link #requires()} is the bits that must already be present. A module can
 * never be installed twice, because the flag it wants is the flag that already blocks it.
 */
public class DroneModuleItem extends Item {

    private final int flag;
    private final int requires;

    public DroneModuleItem(Properties properties, int flag, int requires) {
        super(properties);
        this.flag = flag;
        this.requires = requires;
    }

    public int flag() {
        return this.flag;
    }

    public int requires() {
        return this.requires;
    }

    public boolean canInstallOn(ItemStack drone) {
        int installed = DroneModules.of(drone);
        return DroneModules.supports(DroneModules.attackHull(drone), this.flag)
                && (this.flag != DroneModules.GAUSSIAN || DroneModules.has(DroneModules.activeOf(drone), DroneModules.SURVEY))
                && !(DroneModules.has(this.flag, DroneModules.PAYLOADS) && DroneModules.has(installed, DroneModules.PAYLOADS))
                && (installed & this.flag) == 0 && (installed & this.requires) == this.requires;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> builder, TooltipFlag flag) {
        if (DroneModules.has(this.flag, DroneModules.RECON_ONLY)) {
            builder.accept(Component.translatable("tooltip.descrycraft.role_conflict").withStyle(ChatFormatting.GOLD));
        }
        builder.accept(Component.translatable(this.getDescriptionId() + ".desc")
                .withStyle(ChatFormatting.GRAY));
        if (this.flag == DroneModules.COMPUTE) builder.accept(DroneModules.modelName(stack));
        // One line per prerequisite, named from the module items themselves. The old version
        // hardcoded "requires the customization module" for every module that had any
        // prerequisite at all, which is wrong the moment a module gates on another module rather
        // than on the fitting bay - the signal booster's second tier gates on its first.
        for (Component name : DroneModules.names(this.requires)) {
            builder.accept(Component.translatable("tooltip.descrycraft.requires", name)
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
