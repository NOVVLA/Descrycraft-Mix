package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.item.DroneModules;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;

/** World defocus and detonation blur, drawn before entity outlines and the HUD. */
public final class DroneSignal {
    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withLocation(id("pipeline/signal_blur"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("post/signal_blur"))
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("BlurConfig", UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build();

    private static final ContextKey<Frame> FRAME = new ContextKey<>(id("signal_blur"));
    private static final float[] RADIUS_SCALES = {1.0F, 1.0F, 0.5F, 0.5F, 0.25F, 0.25F, 0.0F, 0.0F};
    private static final MappableRingBuffer[] UNIFORMS = new MappableRingBuffer[RADIUS_SCALES.length];
    private static RenderTarget swap;
    private static CameraScreen.Sweep lastSweep;
    private static int cachedDrone = -1;
    private static int cachedTick;
    private static int broadcastDrone = -1;
    private static long lastScan;
    private static double phase;
    private static float MAX_RADIUS = 6.0F;
    public static final double NO_BATTERY_SEVERITY = 1.8D;

    private record Frame(float radius, float radialBlur, float loss, float tube, float broadcast,
                         int droneId, int tick, boolean gaussian, boolean thermal, CameraScreen.Sweep sweep) {}

    private DroneSignal() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("descrycraft", path);
    }

    public static void applyConfig() {
        MAX_RADIUS = dev.descrycraft.descrycraft.config.DescrycraftConfig.CLIENT.signalMaxBlurRadius
                .get().floatValue();
    }

    public static double amount(ReconDroneEntity drone, double range) {
        // 没装电池的机体画面是全糊的 —— 直接借"最远距离"那一档再往上加，而不是另做一套效果：
        // 玩家已经知道画面糊是什么意思，缺的只是一个"为什么糊"的提示，那个提示在 DroneHud 里。
        if (!drone.hasBattery()) {
            return NO_BATTERY_SEVERITY;
        }
        if (drone.broadcast()) {
            // Half the remaining clarity every 20 blocks, with a stable floor from 128 onwards.
            return Math.clamp((1 - Math.pow(0.5, (range - 32) / 20)) / (1 - Math.pow(0.5, 4.8)), 0, 1);
        }
        double onset = drone.staticOnset();
        double end = drone.linkRange() * (drone.isAttackDrone() ? 0.80D : 1.0D);
        double span = end - onset;
        if (span <= 0.0D) {
            return 0.0D;
        }
        return Mth.clamp((range - onset) / span, 0.0D, 1.0D);
    }

    static double visualLoss(ReconDroneEntity drone, double range) {
        if (drone.broadcast()) return 0; // No analog snow, dropout or audio hiss.
        double loss = amount(drone, range);
        return drone.hasBattery() ? loss * DroneController.effects() : loss;
    }

    /** Capture gameplay state during extraction, before the renderer consumes this frame. */
    public static void extract(LevelRenderState state) {
        Minecraft minecraft = Minecraft.getInstance();
        Frame frame = null;
        var live = CameraScreen.live();
        var sweep = live == null ? null : live.sweep();
        if (CameraScreen.thermal() || sweep != null) {
            frame = new Frame(0, 0, 0, 0, 0, -1, 0, false, CameraScreen.thermal(), sweep);
        } else if (DroneController.isLinked() && minecraft.player != null
                && minecraft.getCameraEntity() instanceof ReconDroneEntity drone) {
            double distance = Math.sqrt(drone.distanceToSqr(minecraft.player));
            float loss = (float) visualLoss(drone, distance);
            // Keep the monochrome penalty independent of animated noise and comfort options.
            float tube = !drone.broadcast() && drone.isAttackDrone() && drone.hasBattery() ? (float) amount(drone, distance) : 0.0F;
            frame = new Frame(MAX_RADIUS * loss, DroneShake.radialBlur(),
                    drone.hasBattery() ? loss : 0.0F, tube, drone.broadcast() ? (float) amount(drone, distance) : 0,
                    drone.getId(), drone.tickCount, drone.hasModule(DroneModules.GAUSSIAN), false, null);
        }
        state.setRenderData(FRAME, frame);
    }

    public static void renderLevelStage(LevelRenderState state) {
        Frame frame = state.getRenderData(FRAME);
        if (frame == null) {
            release();
            return;
        }
        if (frame.broadcast() <= 0) broadcastDrone = -1;
        boolean clear = frame.broadcast() <= 0 && frame.tube() <= 0.0F && frame.loss() < 0.12F
                && frame.radius() < 0.5F && frame.radialBlur() <= 0.001F;
        if (clear && !frame.gaussian() && !frame.thermal() && frame.sweep() == null) {
            cachedDrone = -1;
            return;
        }

        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (main.width <= 0 || main.height <= 0) {
            return;
        }
        if (swap == null || swap.width != main.width || swap.height != main.height
                || swap.getColorTexture().getFormat() != main.getColorTexture().getFormat()) {
            release();
            swap = new TextureTarget("Descrycraft signal blur", main.width, main.height,
                    main.getColorTexture().getFormat(), null);
        }

        // Keep the prior field in swap. Only the newly swept pixels are written this frame.
        boolean digital = frame.broadcast() > 0;
        long now = System.nanoTime();
        double advance = digital ? (now - lastScan) * 1e-9 * (16 + 104 * Math.pow(1 - frame.broadcast(), 2)) : 0;
        float span = broadcastDrone == frame.droneId() ? (float) Math.clamp(advance, 0, 2) : 2;
        if (digital) {
            phase = (phase + span) % 2;
            lastScan = now;
            broadcastDrone = frame.droneId();
        }

        // Pass six leaves a clean feed in swap. Briefly repeat it under the live noise overlay.
        int age = frame.tick() - cachedTick;
        int last = RADIUS_SCALES.length - 1;
        boolean freeze = frame.loss() > 0.72F && frame.radialBlur() <= 0.001F
                && frame.droneId() == cachedDrone && age >= 0 && age <= 3 && frame.tick() % 37 < 3;
        // Each pass owns a ring buffer so eight draws cannot overwrite each other's uniforms.
        var camera = state.cameraRenderState;
        var sweep = frame.sweep();
        for (int index = digital || clear ? last - 1 : freeze ? last : 0; index < RADIUS_SCALES.length; index++) {
            if (UNIFORMS[index] == null) {
                UNIFORMS[index] = new MappableRingBuffer(() -> "Descrycraft BlurConfig",
                        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, 48);
            }
            MappableRingBuffer uniforms = UNIFORMS[index];
            float radius = frame.radius() * RADIUS_SCALES[index];
            float radial = !digital && index >= 6 ? frame.radialBlur() * (index == 6 ? 1.0F : 0.5F) : 0.0F;
            try (var mapped = uniforms.currentBuffer().map(false, true)) {
                var builder = Std140Builder.intoBuffer(mapped.data());
                if (sweep != null) {
                    // Reuse the two clear-feed passes: accumulate one rectified strip, then crop the mosaic.
                    boolean invert = camera.projectionMatrix.m11() < 0;
                    if (index != last) {
                        var strip = sweep.strip();
                        boolean reset = lastSweep == null || lastSweep.optics() != sweep.optics()
                                || lastSweep.thermal() != sweep.thermal();
                        builder.putVec4((float) strip.scale(), (float) strip.shiftX(),
                                        (float) (invert ? -strip.shiftY() : strip.shiftY()), (float) strip.scaleY())
                                .putVec4((float) strip.left(), (float) strip.right(), reset ? 1 : 0,
                                        sweep.thermal() ? -3 : -4);
                    } else {
                        float size = 1F / sweep.zoom();
                        builder.putVec4(size, (float) sweep.x(), (float) (invert ? 1 - size - sweep.y() : sweep.y()), 0)
                                .putVec4(0, 0, 0, -5);
                    }
                    builder.putVec4(0, 0, 0, 0);
                } else builder.putVec4(radius,
                        index % 2 == 0 ? 1.0F : 0.0F, index % 2 == 0 ? 0.0F : 1.0F, radial)
                        .putVec4(digital ? (float) phase : index == last ? frame.loss() : 0.0F,
                                digital ? span : frame.tick() % 12000,
                                index == last ? frame.tube() : 0.0F,
                                frame.thermal() ? (index == last ? -2 : -1)
                                        : digital ? (index == last ? -1 : frame.broadcast()) : 0)
                        .putVec4(index == last && frame.gaussian() ? Camera.PROJECTION_Z_NEAR : 0,
                                camera.depthFar, 1 / camera.projectionMatrix.m00(), 1 / camera.projectionMatrix.m11());
            }
            RenderTarget input = index % 2 == 0 ? main : swap;
            RenderTarget output = index % 2 == 0 ? swap : main;
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            try (var pass = encoder.createRenderPass(() -> "Descrycraft signal blur",
                    output.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("BlurConfig", uniforms.currentBuffer());
                pass.setUniform("InSampler", input.getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setUniform("DepthSampler", main.getDepthTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.draw(3, 1, 0, 0);
            }
            uniforms.rotate();
        }
        lastSweep = sweep;
        if (!freeze) {
            cachedDrone = frame.loss() > 0.72F && frame.radialBlur() <= 0.001F ? frame.droneId() : -1;
            cachedTick = frame.tick();
        }
    }

    private static void release() {
        lastSweep = null;
        broadcastDrone = -1;
        cachedDrone = -1;
        if (swap != null) {
            swap.destroyBuffers();
            swap = null;
        }
        for (int index = 0; index < UNIFORMS.length; index++) {
            if (UNIFORMS[index] != null) {
                UNIFORMS[index].close();
                UNIFORMS[index] = null;
            }
        }
    }
}
