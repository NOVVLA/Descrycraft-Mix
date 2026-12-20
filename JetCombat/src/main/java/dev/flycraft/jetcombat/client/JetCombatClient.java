package dev.flycraft.jetcombat.client;

import dev.descrycraft.descrycraft.client.DroneController;
import dev.descrycraft.descrycraft.client.DroneRenderer;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.flycraft.jetcombat.CombatSounds;
import dev.flycraft.jetcombat.JetCombat;
import dev.flycraft.jetcombat.network.FireControl;
import dev.flycraft.jetcombat.network.FlightSnapshot;
import dev.flycraft.jetcombat.network.WeaponStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = JetCombat.ID, dist = Dist.CLIENT)
public final class JetCombatClient {
    static final KeyMapping.Category CATEGORY = new KeyMapping.Category(JetCombat.id("controls"));
    private static final int REFRESH_TICKS = 8;

    private static ClientLevel observedLevel;
    private static int lastDrone = -1;
    private static boolean lastTrigger;
    private static int refresh;
    private static WeaponStatus status;
    private static int hitTicks;

    public JetCombatClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CombatEffects.SPEC);
        modBus.addListener(JetCombatClient::registerKeys);
        modBus.addListener(JetCombatClient::registerPayloads);
        modBus.addListener(BoltParticle::register);
        modBus.addListener(JetCombatClient::registerRenderers);
        NeoForge.EVENT_BUS.addListener(JetCombatClient::tick);
        NeoForge.EVENT_BUS.addListener(FlightHud::render);
        NeoForge.EVENT_BUS.addListener(JetCombatClient::registerCommands);
    }

    static ReconDroneEntity jet(Minecraft game) {
        if (game.level == null || game.player == null || !DroneController.isLinked()) {
            return null;
        }
        return game.level.getEntity(DroneController.getLinkedId()) instanceof ReconDroneEntity drone
                && drone.jet() && drone.hasBattery() && !drone.isDetonated() && !drone.isDestroyed() && !drone.isRecalling()
                ? drone : null;
    }

    static WeaponStatus status(int droneId) {
        return status != null && status.droneId() == droneId ? status : null;
    }

    static boolean showHit(int droneId) {
        return hitTicks > 0 && status(droneId) != null;
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        JetFlightClient.registerKeys(event);
    }

    private static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("jetcombat")
                .then(Commands.literal("effects").executes(context -> {
                    boolean light = CombatEffects.toggle();
                    context.getSource().sendSuccess(() -> Component.translatable(
                            light ? "hud.jetcombat.effects_light" : "hud.jetcombat.effects_full"), false);
                    return 1;
                }))
                .then(Commands.literal("vectoring").executes(context -> {
                    if (!JetFlightClient.requested()) {
                        context.getSource().sendFailure(Component.translatable("command.jetcombat.need_p1"));
                        return 0;
                    }
                    boolean enabled = JetFlightClient.toggleVectoring();
                    context.getSource().sendSuccess(() -> Component.translatable(
                            enabled ? "command.jetcombat.vectoring_on" : "command.jetcombat.vectoring_off"), false);
                    return 1;
                })));
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(JetCombat.TRAINING_DRONE.get(), DroneRenderer::new);
    }

    private static void registerPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(FlightSnapshot.TYPE, (packet, context) -> JetFlightClient.receive(packet));
        event.register(WeaponStatus.TYPE, (packet, context) -> {
            WeaponStatus previous = status;
            if (previous == null || previous.droneId() != packet.droneId()) hitTicks = 0;
            status = packet.droneId() < 0 ? null : packet;
            if (packet.droneId() < 0 || packet.droneId() != lastDrone) return;
            if (packet.hit()) {
                hitTicks = 7;
                play(CombatSounds.HIT.get(), 0.54F);
            }
            if (packet.fired()) play(CombatSounds.FIRE.get(), 0.48F);
            if (previous != null && previous.droneId() == packet.droneId()
                    && previous.overheated() != packet.overheated()) {
                play(packet.overheated() ? CombatSounds.LOCK.get() : CombatSounds.READY.get(), 0.52F);
            }
        });
    }

    private static void play(SoundEvent sound, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, volume));
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft game = Minecraft.getInstance();
        if (observedLevel != game.level) {
            observedLevel = game.level;
            lastDrone = -1;
            lastTrigger = false;
            status = null;
            hitTicks = 0;
            refresh = 0;
        }
        ReconDroneEntity drone = jet(game);
        JetFlightClient.tick(game, drone);
        if (game.level == null || game.player == null || game.getConnection() == null) return;
        if (hitTicks > 0) hitTicks--;
        int id = drone == null ? -1 : drone.getId();
        boolean firing = drone != null && game.gui.screen() == null && game.options.keyAttack.isDown();
        if (id != lastDrone) {
            status = null;
            hitTicks = 0;
        }
        if (id != lastDrone || firing != lastTrigger || (id >= 0 && --refresh <= 0)) {
            ClientPacketDistributor.sendToServer(new FireControl(id, firing));
            refresh = REFRESH_TICKS;
            lastDrone = id;
            lastTrigger = firing;
        }
    }
}
