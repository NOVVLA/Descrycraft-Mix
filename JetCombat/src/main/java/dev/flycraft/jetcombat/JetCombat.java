package dev.flycraft.jetcombat;

import dev.flycraft.jetcombat.network.FireControl;
import dev.flycraft.jetcombat.network.FlightInput;
import dev.flycraft.jetcombat.network.FlightSnapshot;
import dev.flycraft.jetcombat.network.WeaponStatus;
import dev.flycraft.jetcombat.server.LaserCannon;
import dev.flycraft.jetcombat.server.JetFlightServer;
import dev.flycraft.jetcombat.server.PracticeRange;
import dev.flycraft.jetcombat.server.TrainingDrone;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

@Mod(JetCombat.ID)
public final class JetCombat {
    public static final String ID = "jetcombat";
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final Supplier<SimpleParticleType> BOLT =
            PARTICLES.register("bolt", () -> new SimpleParticleType(false));
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final Supplier<EntityType<TrainingDrone>> TRAINING_DRONE = ENTITIES.register("training_drone",
            key -> EntityType.Builder.<TrainingDrone>of(TrainingDrone::new, MobCategory.MISC)
                    .sized(0.8F, 0.45F).eyeHeight(0.3F).clientTrackingRange(8).updateInterval(2)
                    .noSave().noSummon().build(ResourceKey.create(Registries.ENTITY_TYPE, key)));

    public JetCombat(IEventBus modBus) {
        PARTICLES.register(modBus);
        ENTITIES.register(modBus);
        CombatSounds.SOUNDS.register(modBus);
        modBus.addListener(JetCombat::registerPayloads);
        NeoForge.EVENT_BUS.addListener(PracticeRange::tick);
        NeoForge.EVENT_BUS.addListener(PracticeRange::commands);
        NeoForge.EVENT_BUS.addListener(PracticeRange::logout);
        NeoForge.EVENT_BUS.addListener(PracticeRange::unload);
        NeoForge.EVENT_BUS.addListener(LaserCannon::tickLevel);
        NeoForge.EVENT_BUS.addListener(LaserCannon::unloadLevel);
        NeoForge.EVENT_BUS.addListener(LaserCannon::logout);
        NeoForge.EVENT_BUS.addListener(JetFlightServer::tick);
        NeoForge.EVENT_BUS.addListener(JetFlightServer::unload);
    }

    public static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(ID, name);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("2")
                .playToServer(FireControl.TYPE, FireControl.CODEC, LaserCannon::handleControl)
                .playToServer(FlightInput.TYPE, FlightInput.CODEC, JetFlightServer::receive)
                .playToClient(WeaponStatus.TYPE, WeaponStatus.CODEC)
                .playToClient(FlightSnapshot.TYPE, FlightSnapshot.CODEC);
    }
}
