package dev.flycraft.jetcombat.mixin;

import dev.descrycraft.descrycraft.client.DroneRenderState;
import dev.flycraft.jetcombat.client.JetRenderPose;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(DroneRenderState.class)
abstract class JetRenderStateMixin implements JetRenderPose {
    @Unique private Quaternionf jetcombat$pose;

    @Override
    public Quaternionf jetcombat$getPose() { return jetcombat$pose; }

    @Override
    public void jetcombat$setPose(Quaternionf pose) { jetcombat$pose = pose; }
}
