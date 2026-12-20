package dev.flycraft.jetcombat;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class CombatSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, JetCombat.ID);
    public static final Supplier<SoundEvent> FIRE = register("cannon.fire");
    public static final Supplier<SoundEvent> LOCK = register("cannon.lock");
    public static final Supplier<SoundEvent> READY = register("cannon.ready");
    public static final Supplier<SoundEvent> HIT = register("cannon.hit");

    private CombatSounds() {}

    private static Supplier<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(JetCombat.id(name)));
    }
}
