package dev.descrycraft.descrycraft.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntityRenderer.class)
public interface ScanLivingRendererAccess {
    @Invoker("setupRotations")
    void descrycraft$scanRotations(LivingEntityRenderState state, PoseStack pose, float yaw, float scale);
    @Invoker("scale")
    void descrycraft$scanScale(LivingEntityRenderState state, PoseStack pose);
}
