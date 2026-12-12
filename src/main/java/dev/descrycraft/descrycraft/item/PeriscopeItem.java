package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.registry.ModItems;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpyglassItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class PeriscopeItem extends SpyglassItem {
    public PeriscopeItem(Properties properties) { super(properties); }

    public static boolean raised(Player player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(ModItems.PERISCOPE.get());
    }

    public static Vec3 lens(Player player) {
        return new Vec3(player.getX(), player.getBoundingBox().maxY + 2.5, player.getZ());
    }

    public static boolean clear(Player player) {
        Vec3 top = lens(player);
        return player.level().isInWorldBounds(BlockPos.containing(top))
                && player.level().clip(new ClipContext(player.getEyePosition(), top.add(0, 0.08, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!clear(player)) {
            if (!level.isClientSide()) player.sendOverlayMessage(Component.translatable("scope.descrycraft.ceiling"));
            return InteractionResult.FAIL;
        }
        return super.use(level, player, hand);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (user instanceof Player player && !clear(player)) player.stopUsingItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("item.descrycraft.periscope.desc"));
    }
}
