package dev.descrycraft.descrycraft.mixin;

import dev.descrycraft.descrycraft.item.PeriscopeItem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class PeriscopeCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void descrycraft$raise(float partial, CallbackInfo ci) {
        var camera = (Camera) (Object) this;
        var player = Minecraft.getInstance().player;
        if (camera.entity() != player || camera.isDetached() || !PeriscopeItem.raised(player)) return;
        var lens = player.getPosition(partial).add(PeriscopeItem.lens(player).subtract(player.position()));
        if (PeriscopeItem.clear(player)) setPosition(lens);
    }
}
