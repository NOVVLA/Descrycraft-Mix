package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.BayonetCharge;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LootItemRandomChanceWithEnchantedBonusCondition.class)
abstract class ChargeLootItemRandomChanceWithEnchantedBonusConditionMixin {
    @Inject(method = "test(Lnet/minecraft/world/level/storage/loot/LootContext;)Z", at = @At("HEAD"), cancellable = true)
    private void descrycraft$guarantee(LootContext context, CallbackInfoReturnable<Boolean> cir) {
        if (BayonetCharge.guaranteedLoot(context)) cir.setReturnValue(true);
    }
}
