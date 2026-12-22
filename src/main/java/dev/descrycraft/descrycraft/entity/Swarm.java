package dev.descrycraft.descrycraft.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Server-side index of loaded formation members. The entity saves its own membership. */
public final class Swarm {
    private record Key(ServerLevel level, UUID owner, UUID group) {}
    private static final Map<Key, List<Swarm>> LOADED = new HashMap<>();
    private final ReconDroneEntity drone;
    private UUID group;
    private Key key;
    private long sequence;
    private int spacing = 1;

    public Swarm(ReconDroneEntity drone) {
        this.drone = drone;
    }

    public void join(UUID group, long time) {
        this.group = group;
        sequence = time * 16;
        var existing = LOADED.get(new Key((ServerLevel) drone.level(), drone.getOwnerUUID(), group));
        if (existing != null && !existing.isEmpty()) {
            sequence = Math.max(sequence, existing.getLast().sequence + 1);
            spacing = existing.getFirst().spacing;
        }
    }

    public void read(ValueInput input) {
        group = input.read("FlightGroup", UUIDUtil.CODEC).orElse(null);
        sequence = input.getLongOr("LaunchOrder", 0);
        spacing = Math.clamp(input.getIntOr("Spacing", 1), 0, 2);
    }

    public void write(ValueOutput output) {
        if (group == null) return;
        output.store("FlightGroup", UUIDUtil.CODEC, group);
        output.putLong("LaunchOrder", sequence);
        output.putInt("Spacing", spacing);
    }

    public void added() {
        if (group == null || key != null || drone.isDestroyed() || drone.getOwnerUUID() == null
                || !(drone.level() instanceof ServerLevel level)) return;
        key = new Key(level, drone.getOwnerUUID(), group);
        var members = LOADED.computeIfAbsent(key, k -> new ArrayList<>());
        members.add(this);
        members.sort(Comparator.comparingLong((Swarm s) -> s.sequence).thenComparing(s -> s.drone.getUUID()));
    }

    public void removed() {
        if (key == null) return;
        var members = LOADED.get(key);
        members.remove(this);
        if (members.isEmpty()) LOADED.remove(key);
        key = null;
    }

    private boolean airborne() {
        return !drone.isRemoved() && !drone.isDestroyed() && drone.hasBattery()
                && !drone.isRecalling() && !drone.isDetonated();
    }

    public List<ReconDroneEntity> members() {
        if (key == null) return List.of(drone);
        return LOADED.get(key).stream().filter(Swarm::airborne).map(s -> s.drone).toList();
    }

    public ReconDroneEntity leader() {
        if (key != null) for (Swarm member : LOADED.get(key)) if (member.airborne()) return member.drone;
        return drone;
    }

    public int leaderId() {
        return key == null || !airborne() ? -1 : leader().getId();
    }

    public int spacing() {
        return leader().swarm.spacing;
    }

    public boolean recall() {
        if (leader() != drone) return false;
        var flight = members();
        if (!drone.beginRecall()) return false;
        for (var other : flight) if (other != drone) other.beginRecall();
        return true;
    }

    public void cycleSpacing() {
        if (key == null) return;
        int next = (spacing() + 1) % 3;
        for (Swarm member : LOADED.get(key)) member.spacing = next;
    }

    /** A parked leader keeps the formation together. Each wing uses its own flight collision rules. */
    public boolean fly() {
        if (key == null || !airborne()) return false;
        var lead = leader();
        if (lead == drone || drone.isVehicle()) return false;
        if (drone.isPiloted()) drone.disconnectPilot();
        drone.setDeltaMovement(Vec3.ZERO);
        if (lead.isCharging()) return true;
        int index = members().indexOf(drone) - 1;
        if (index < 0) return false;
        double radius = switch (lead.swarm.spacing) { case 0 -> 1.4; case 2 -> 4.5; default -> 2.6; };
        double angle = Math.toRadians(lead.getYRot()) + index * (Math.PI / 4);
        Vec3 target = lead.position().add(Math.sin(angle) * radius, 0, -Math.cos(angle) * radius);
        Vec3 delta = target.subtract(drone.position());
        double length = delta.length();
        if (length > 0.025) {
            Vec3 step = delta.scale(Math.min(0.40, drone.flightSpeed() / length));
            BlockPos next = BlockPos.containing(drone.position().add(step));
            if (key.level.hasChunkAt(next) && key.level.getWorldBorder().isWithinBounds(next)) {
                if (drone.jet()) {
                    int power = Math.clamp((int) Math.ceil(10 * step.length() / drone.flightSpeed()), 1, 10);
                    drone.flyJet(key.level, step, power);
                } else drone.move(MoverType.SELF, drone.clipSling(drone.avoidScannedTerrain(step)));
            }
        }
        drone.setYRot(lead.getYRot());
        drone.setXRot(lead.getXRot());
        drone.setRoll(lead.getRoll());
        return true;
    }
}
