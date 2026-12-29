package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

public final class PatrolScope {
    static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("descrycraft", "pipeline/patrol_lens"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(Identifier.fromNamespaceAndPath("descrycraft", "post/patrol_lens"))
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("LensConfig", UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build();

    private static TextureTarget lens;
    private static java.util.function.BooleanSupplier emplacement = () -> false;
    private static final boolean CUSTOM_TERRAIN = net.neoforged.fml.ModList.get().isLoaded("sodium")
            || net.neoforged.fml.ModList.get().isLoaded("iris");
    private static boolean active, emplacementView;

    public static void registerEmplacement(java.util.function.BooleanSupplier activeScope) {
        emplacement = activeScope;
    }
    private static java.util.function.Function<Float, net.minecraft.world.phys.Vec3> eye = partial -> null;
    public static void registerEye(java.util.function.Function<Float, net.minecraft.world.phys.Vec3> provider) {
        eye = provider;
    }
    public static net.minecraft.world.phys.Vec3 emplacementEye(float partial) { return eye.apply(partial); }
    private static ProjectionMatrixBuffer projection;
    private static MappableRingBuffer background, overlay;
    private static float diameter, scale;
    private static boolean rendered;
    private static final float ZOOM = 4;
    private static double hudRadius;

    private static float lensDiameter(float hudFov) {
        return (float) (PatrolView.RADIUS / (PatrolView.DEPTH * Math.tan(Math.toRadians(hudFov) / 2)));
    }

    // HUD extraction precedes lens compositing. Use the same camera state, not last frame's target.
    static void prepareHud(int height) {
        hudRadius = 0;
        if (!PatrolOverlay.firstPerson() || PatrolOverlay.aim() < .94F) return;
        var camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        if (!camera.isPanoramicMode && camera.hudFov > 0) hudRadius = height * .5 * Math.clamp(lensDiameter(camera.hudFov), .25F, .84F);
    }

    static double markerFocal(double focal, double x, double y) {
        if (hudRadius == 0) return focal;
        double distance = Math.hypot(x, y) * focal;
        if (distance * ZOOM < hudRadius * .982) return focal * ZOOM;
        return distance > hudRadius * 1.12 ? focal : 0;
    }

    static net.minecraft.world.phys.Vec3 center(net.minecraft.world.entity.LivingEntity entity) {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        return entity.getBoundingBox().getCenter().add(entity.getPosition(partial).subtract(entity.position()));
    }

    // Sodium and Iris own their world passes. Sample their resolved scene every frame
    // without changing the projection that will be presented outside the lens.
    public static void startFrame() {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        boolean mount = emplacement.getAsBoolean();
        active = rendered = false;
        if (mc.gui.hud.isHidden() || camera.isPanoramicMode || camera.hudFov <= 0
                || (!mount && (!PatrolOverlay.firstPerson() || PatrolOverlay.aim() < .94F))) {
            return;
        }
        var main = mc.gameRenderer.mainRenderTarget();
        if (main.height <= 0 || main.width <= 0) return;
        emplacementView = mount;
        diameter = mount ? .68F : Math.clamp(lensDiameter(camera.hudFov), .25F, .84F);
        scale = ZOOM / diameter;
        int size = Math.clamp((int) Math.ceil(main.height * diameter), 128, 1536);
        if (lens == null || lens.width != size || lens.getColorTexture().getFormat() != main.getColorTexture().getFormat()) {
            release();
            lens = new TextureTarget("Scope view", size, size, main.getColorTexture().getFormat(), GpuFormat.D32_FLOAT);
            projection = new ProjectionMatrixBuffer("Scope view");
            background = uniform();
            overlay = uniform();
        }
        active = true;
    }

    public static boolean begin() { return active && !CUSTOM_TERRAIN; }

    public static void resolvedWorld() {
        if (active && !rendered) {
            blit(true);
            rendered = true;
        }
    }

    public static void render(ChunkSectionsToRender chunks, FeatureRenderDispatcher.PreparedFrame frame,
                              GpuSampler sampler, GpuBufferSlice fog) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        if (sampler == null) return;

        // Preserve the resolved sky behind the geometry, then replay the actual draw lists
        // before LevelRenderer closes them. Never extract a second world or consume its entity list twice.
        blit(true);
        Matrix4f zoom = new Matrix4f(camera.projectionMatrix);
        float focal = zoom.m11() * scale;
        zoom.m00(Math.copySign(focal, zoom.m00())).m11(focal);
        var oldProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldType = RenderSystem.getProjectionType();
        var oldFog = RenderSystem.getShaderFog();
        RenderSystem.setProjectionMatrix(projection.getBuffer(zoom), ProjectionType.PERSPECTIVE);
        RenderSystem.setShaderFog(fog);
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Patrol magnified world", lens.getColorTextureView(), Optional.empty(),
                lens.getDepthTextureView(), OptionalDouble.of(0))) {
            RenderSystem.bindDefaultUniforms(pass);
            var atlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
            chunks.renderGroup(ChunkSectionLayerGroup.OPAQUE, pass, sampler, atlas, false);
            frame.executeSolid(pass);
            frame.executeTranslucent(pass);
            chunks.renderGroup(ChunkSectionLayerGroup.TRANSLUCENT, pass, sampler, atlas, false);
            frame.executeTranslucentAfterTerrain(pass);
        } finally {
            RenderSystem.setProjectionMatrix(oldProjection, oldType);
            RenderSystem.setShaderFog(oldFog);
        }
        rendered = true;
    }

    public static void composite() {
        if (active && rendered) blit(false);
        rendered = active = false;
    }

    private static MappableRingBuffer uniform() {
        return new MappableRingBuffer(() -> "Patrol lens", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, 32);
    }

    private static void blit(boolean sky) {
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        var src = sky ? main : lens;
        var dst = sky ? lens : main;
        var ubo = sky ? background : overlay;
        try (var mapped = ubo.currentBuffer().map(false, true)) {
            Std140Builder.intoBuffer(mapped.data()).putVec4(main.width, main.height, diameter, scale)
                    .putVec4(sky ? 1 : 0, PatrolOverlay.ready() ? 1 : 0, PatrolOverlay.aim(), emplacementView ? 1 : 0);
        }
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Patrol glass",
                dst.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("LensConfig", ubo.currentBuffer());
            pass.setUniform("InSampler", src.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
        ubo.rotate();
    }

    public static void release() {
        active = rendered = false;
        if (lens == null) return;
        lens.destroyBuffers();
        projection.close();
        overlay.close();
        background.close();
        lens = null;
    }
}
