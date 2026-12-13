package dev.descrycraft.descrycraft.client;

import dev.descrycraft.descrycraft.Descrycraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

final class PatrolTracer extends SingleQuadParticle {
    static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(Descrycraft.TRACER.get(), sprites ->
                (type, level, x, y, z, dx, dy, dz, rng) ->
                        new PatrolTracer(level, x, y, z, dx, dy, dz, sprites.get(rng)));
    }

    private PatrolTracer(ClientLevel level, double x, double y, double z, double dx, double dy,
                         double dz, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
        xo = x;
        yo = y;
        zo = z;
        setPos(x + dx, y + dy, z + dz);
        quadSize = .042F;
        rCol = 1;
        gCol = .87F;
        bCol = .08F;
    }

    // Each segment lives for one frame interval between world ticks.
    @Override public void tick() { remove(); }
    @Override protected Layer getLayer() { return Layer.OPAQUE; }
    @Override public int getLightCoords(float partial) { return 15728880; }
}
