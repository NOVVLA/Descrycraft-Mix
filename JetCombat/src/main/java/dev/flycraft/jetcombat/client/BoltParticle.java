package dev.flycraft.jetcombat.client;

import dev.flycraft.jetcombat.JetCombat;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

final class BoltParticle extends SingleQuadParticle {
    private static final int TAIL_SAMPLES = 6;
    private static final float FULL_BRIGHT_SIZE = 0.19F;

    static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(JetCombat.BOLT.get(), sprites ->
                (type, level, x, y, z, dx, dy, dz, random) ->
                        new BoltParticle(level, x, y, z, dx, dy, dz, sprites.get(random)));
    }

    private BoltParticle(ClientLevel level, double x, double y, double z,
                         double dx, double dy, double dz, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
        xo = x;
        yo = y;
        zo = z;
        setPos(x + dx, y + dy, z + dz);
        quadSize = FULL_BRIGHT_SIZE;
    }

    @Override
    public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
        Vec3 eye = camera.position();
        float headX = (float) (Mth.lerp(partialTick, xo, x) - eye.x);
        float headY = (float) (Mth.lerp(partialTick, yo, y) - eye.y);
        float headZ = (float) (Mth.lerp(partialTick, zo, z) - eye.z);
        var rotation = camera.rotation();
        if (!CombatEffects.lightweight()) {
            double dx = x - xo;
            double dy = y - yo;
            double dz = z - zo;
            double scale = Math.min(1, 1.25 / Math.sqrt(dx * dx + dy * dy + dz * dz));
            for (int sample = TAIL_SAMPLES; sample > 0; sample--) {
                float fraction = (float) sample / TAIL_SAMPLES;
                float tailX = headX - (float) (dx * scale * fraction);
                float tailY = headY - (float) (dy * scale * fraction);
                float tailZ = headZ - (float) (dz * scale * fraction);
                state.add(getLayer(), tailX, tailY, tailZ, rotation.x, rotation.y, rotation.z, rotation.w,
                        FULL_BRIGHT_SIZE * (1 - 0.4F * fraction), getU0(), getU1(), getV0(), getV1(),
                        ARGB.colorFromFloat(0.85F - 0.65F * fraction, 1, 1, 1), getLightCoords(partialTick));
            }
        }
        state.add(getLayer(), headX, headY, headZ, rotation.x, rotation.y, rotation.z, rotation.w,
                FULL_BRIGHT_SIZE, getU0(), getU1(), getV0(), getV1(), 0xFFFFFFFF, getLightCoords(partialTick));
    }

    @Override
    public void tick() {
        remove();
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    @Override
    public int getLightCoords(float partialTick) {
        return 0xF000F0;
    }
}
