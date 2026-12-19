package dev.descrycraft.aiming;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.core.component.DataComponentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AmmoComponents {
    private static final DeferredRegister<DataComponentType<?>> TYPES =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, ObservationAiming.ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ROUNDS =
            TYPES.register("rounds", () -> DataComponentType.<Integer>builder().persistent(Codec.intRange(0, 100))
                    .networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SUPPLY =
            TYPES.register("supply", () -> DataComponentType.<Integer>builder().persistent(Codec.intRange(0, 3000))
                    .networkSynchronized(ByteBufCodecs.VAR_INT).build());
    private AmmoComponents() {}
    public static void register(net.neoforged.bus.api.IEventBus bus) { TYPES.register(bus); }
}
