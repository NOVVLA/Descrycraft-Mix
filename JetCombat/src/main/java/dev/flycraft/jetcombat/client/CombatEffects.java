package dev.flycraft.jetcombat.client;

import net.neoforged.neoforge.common.ModConfigSpec;

final class CombatEffects {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue LIGHTWEIGHT;

    static {
        var builder = new ModConfigSpec.Builder();
        LIGHTWEIGHT = builder.comment("Draw the laser head only. The HUD and hit feedback are unchanged.")
                .define("lightweightEffects", true);
        SPEC = builder.build();
    }

    private CombatEffects() {}

    static boolean lightweight() { return LIGHTWEIGHT.get(); }

    static boolean toggle() {
        boolean enabled = !lightweight();
        LIGHTWEIGHT.set(enabled);
        SPEC.save();
        return enabled;
    }
}
