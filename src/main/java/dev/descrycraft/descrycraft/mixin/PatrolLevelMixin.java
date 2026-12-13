package dev.descrycraft.descrycraft.mixin;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.descrycraft.descrycraft.client.PatrolScope;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class PatrolLevelMixin {
    @Shadow @Final private LevelTargetBundle targets;
    @Shadow private GpuSampler chunkLayerSampler;

    @Inject(method = "addMainPass", at = @At("RETURN"))
    private void descrycraft$scope(FrameGraphBuilder graph, FeatureRenderDispatcher.PreparedFrame frame,
                                    GpuBufferSlice fog, ChunkSectionsToRender chunks, boolean depth, CallbackInfo ci) {
        if (!PatrolScope.begin()) return;
        var pass = graph.addPass("descrycraft_patrol_scope");
        pass.reads(targets.main);
        pass.disableCulling();
        pass.executes(() -> PatrolScope.render(chunks, frame, chunkLayerSampler, fog));
    }
}
