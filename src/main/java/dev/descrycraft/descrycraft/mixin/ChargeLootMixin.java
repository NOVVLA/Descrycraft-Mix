package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.BayonetCharge;
import java.util.function.Consumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class ChargeLootMixin {
    // Only duplicate the death table. Equipment and container contents are dropped separately.
    @ModifyVariable(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;"
            + "Lnet/minecraft/world/damagesource/DamageSource;ZLnet/minecraft/resources/ResourceKey;"
            + "Ljava/util/function/Consumer;)V", at = @At("HEAD"), argsOnly = true)
    private Consumer<ItemStack> descrycraft$bonusLoot(Consumer<ItemStack> output) {
        if (!BayonetCharge.bonusLoot((LivingEntity) (Object) this)) return output;
        return stack -> {
            var extra = stack.copy();
            output.accept(stack);
            output.accept(extra);
        };
    }
}
