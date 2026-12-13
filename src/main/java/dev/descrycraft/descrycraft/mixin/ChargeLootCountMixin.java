package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.BayonetCharge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SetItemCountFunction.class)
abstract class ChargeLootCountMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "run",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;setCount(I)V"))
    private void descrycraft$minimumCount(ItemStack stack, int count,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, ItemStack input, LootContext context) {
        original.call(stack, BayonetCharge.guaranteedLoot(context) ? Math.max(1, count) : count);
    }
}
