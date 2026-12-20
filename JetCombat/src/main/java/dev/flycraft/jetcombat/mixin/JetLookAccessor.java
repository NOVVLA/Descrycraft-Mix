package dev.flycraft.jetcombat.mixin;

import dev.descrycraft.descrycraft.client.DroneController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DroneController.class)
public interface JetLookAccessor {
    @Accessor("lookDesiredYaw")
    static float jetcombat$getDesiredYaw() {
        throw new AssertionError();
    }

    @Accessor("lookDesiredPitch")
    static float jetcombat$getDesiredPitch() {
        throw new AssertionError();
    }
}
