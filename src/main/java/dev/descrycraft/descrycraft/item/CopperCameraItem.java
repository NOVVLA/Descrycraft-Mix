package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class CopperCameraItem extends BlockItem {
    public CopperCameraItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            var plate = player.getItemInHand(hand).getOrDefault(ModDataComponents.PLATE.get(), Plate.NEW);
            dev.descrycraft.descrycraft.client.CameraScreen.inspect(plate);
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                          Consumer<Component> builder, TooltipFlag flag) {
        var plate = stack.getOrDefault(ModDataComponents.PLATE.get(), Plate.NEW);
        builder.accept(Component.translatable("camera.descrycraft.remaining", (plate.remaining() + 1199) / 1200));
        builder.accept(Component.translatable("camera.descrycraft.inspect"));
    }
}
