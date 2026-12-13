package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.server.BayonetCharge;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LootPool.class)
abstract class ChargeLootPoolMixin {
    @Shadow @Final private List<LootPoolEntryContainer> entries;
    @Shadow @Final private Optional<Holder<LootItemCondition>> condition;
    @Shadow @Final private Optional<Holder<LootItemFunction>> modifier;

    @Inject(method = "addRandomItems", at = @At("HEAD"), cancellable = true)
    private void descrycraft$dropEachEntry(Consumer<ItemStack> output, LootContext context, CallbackInfo ci) {
        if (!BayonetCharge.guaranteedLoot(context)) return;
        ci.cancel();
        if (condition.isPresent() && !condition.get().value().test(context)) return;
        var decorated = LootItemFunction.decorate(modifier, output, context);
        for (var entry : entries) entry.expand(context, result -> {
            if (result.getWeight(context.getLuck()) > 0) result.createItemStack(decorated, context);
        });
    }
}
