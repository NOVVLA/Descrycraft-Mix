package dev.descrycraft.descrycraft.camera;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.camera.Photograph.Basis;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.camera.Photograph.Subject;
import dev.descrycraft.descrycraft.network.CameraAlbum;
import dev.descrycraft.descrycraft.firecontrol.FireControlEndpoint;
import dev.descrycraft.descrycraft.firecontrol.FireControlRegistry;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;

public final class FieldCamera extends dev.descrycraft.descrycraft.power.PoweredBlock {
    private static final String SEEN = "descrycraft:photographed";
    private static final TicketController TICKETS = new TicketController(
            Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "copper_camera"), (level, helper) -> {
        for (BlockPos pos : helper.getBlockTickets().keySet()) {
            if (!(level.getBlockEntity(pos) instanceof FieldCamera camera) || !camera.copper || camera.remaining() <= 0)
                helper.removeAllTickets(pos);
        }
    });

    private final boolean copper;
    private final List<Photograph> shots = new ArrayList<>();
    private final Set<UUID> inside = new HashSet<>();
    private record View(List<BlockPos> lenses, boolean control, List<FireControlEndpoint> weapons) {
        static View of(ServerPlayer player, List<BlockPos> lenses) {
            return new View(lenses, FireControlRegistry.enabled(player, lenses), FireControlRegistry.discover(player, lenses));
        }
    }
    private final Map<UUID, View> viewers = new HashMap<>();
    private long nextShot;
    private Plate plate = Plate.NEW;
    private long started = -1;
    private CameraArray.Mount mount;

    public FieldCamera(BlockPos pos, BlockState state) {
        super(ModBlocks.CAMERA_ENTITY.get(), pos, state);
        copper = state.is(ModBlocks.COPPER_CAMERA.get());
    }

    public static void register(RegisterTicketControllersEvent event) { event.register(TICKETS); }

    public static void experience(LivingExperienceDropEvent event) {
        if (event.getAttackingPlayer() != null && event.getEntity().getPersistentData().getBooleanOr(SEEN, false)) {
            event.setDroppedExperience((int) Math.clamp(15L * event.getDroppedExperience(), 0, Integer.MAX_VALUE));
        }
    }

    public List<Photograph> album() { return List.copyOf(shots); }

    CameraArray.Mount mount() { return mount; }

    void installArm(CameraArray.Mount next) {
        if (next.equals(mount)) return;
        mount = next;
        setChanged();
    }

    void open(ServerPlayer viewer, Direction front, List<BlockPos> lenses) {
        if (!copper && !ready(8)) {
            dev.descrycraft.descrycraft.power.Power.warn(viewer);
            return;
        }
        var view = View.of(viewer, lenses);
        viewers.put(viewer.getUUID(), view);
        PacketDistributor.sendToPlayer(viewer, new CameraAlbum(worldPosition, front, album(), false, lenses,
                view.control, view.weapons));
    }

    public void close(ServerPlayer viewer) { viewers.remove(viewer.getUUID()); }

    public boolean fire(ServerPlayer player, FireControlEndpoint endpoint, BlockPos lens, Vec3 target) {
        var view = viewers.get(player.getUUID());
        if (view == null || !view.control || player.level() != level || !player.isAlive() || player.isSpectator()
                || player.getCamera() != player || !player.isWithinBlockInteractionRange(worldPosition, .5)
                || !ready(8) || isRemoved() || !(level instanceof ServerLevel server)
                || server.getGameTime() < nextShot || view.weapons.stream().noneMatch(endpoint::sameGun)
                || !Double.isFinite(target.lengthSqr())) return false;
        nextShot = server.getGameTime() + 1;
        var front = getBlockState().getValue(FieldCameraBlock.FACING);
        var current = CameraArray.find(server, worldPosition, front);
        if (!current.equals(view.lenses) || !current.contains(lens)
                || current.size() == 1 && !FieldCameraBlock.behind(player.getEyePosition(), worldPosition, front)) return false;
        var basis = Basis.of(front);
        Vec3 eye = Vec3.atCenterOf(lens).add(basis.forward().scale(.53));
        Vec3 delta = target.subtract(eye);
        Vec3 local = basis.local(delta);
        if (local.z <= .01 || Math.abs(local.y) > .501 * local.z || Math.abs(local.x) > 2 * local.z
                || delta.lengthSqr() > Rangefinder.RANGE * Rangefinder.RANGE + 1
                || !server.hasChunksAt(BlockPos.min(lens, BlockPos.containing(target)),
                        BlockPos.max(lens, BlockPos.containing(target)))) return false;
        var visible = Rangefinder.trace(server, player, eye, delta.normalize(), delta.length() + .25);
        if (visible == null || visible.distanceToSqr(target) > .25) return false;
        boolean fired = FireControlRegistry.fire(player, current, endpoint, visible);
        if (fired) nextShot = server.getGameTime() + (endpoint.provider().equals(FireControlRegistry.LIVENS) ? 20 : 2);
        return fired;
    }

    private void updateViewers(ServerLevel server, Direction front, Photograph shot) {
        var current = CameraArray.find(server, worldPosition, front);
        viewers.entrySet().removeIf(entry -> {
            var viewer = server.getPlayerByUUID(entry.getKey());
            if (!(viewer instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
                    || !player.isWithinBlockInteractionRange(worldPosition, 0.5)) return true;
            boolean close = current.size() == 1 && !FieldCameraBlock.behind(player.getEyePosition(), worldPosition, front);
            var view = View.of(player, current);
            if (close || !view.equals(entry.getValue()) || shot != null) {
                PacketDistributor.sendToPlayer(player, new CameraAlbum(worldPosition, front,
                        shot == null ? List.of() : List.of(shot), true, close ? List.of() : current,
                        view.control, close ? List.of() : view.weapons));
                entry.setValue(view);
            }
            return close;
        });
    }

    public int remaining() {
        if (started < 0 || level == null) return plate.remaining();
        return (int) Math.clamp(plate.remaining() - (level.getGameTime() - started), 0, plate.remaining());
    }

    private Plate current() { return new Plate(remaining(), plate.exposure()); }

    public ItemStack takePlate() {
        var item = new ItemStack(ModItems.COPPER_CAMERA.get());
        item.set(ModDataComponents.PLATE.get(), current());
        return item;
    }

    @Override protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        if (copper) plate = components.getOrDefault(ModDataComponents.PLATE.get(), Plate.NEW);
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (copper) components.set(ModDataComponents.PLATE.get(), current());
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (mount != null) {
            out.store("InstalledArm", Direction.CODEC, mount.arm());
            out.putInt("ArmBottom", mount.bottom());
        }
        if (!inside.isEmpty()) out.store("InFrame", UUIDUtil.CODEC.listOf(0, 128), inside.stream().limit(128).toList());
        if (copper) out.store("Plate", Plate.CODEC, current());
        else out.store("Album", Photograph.ALBUM, shots);
    }

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        mount = input.read("InstalledArm", Direction.CODEC).filter(d -> !d.getAxis().isVertical())
                .map(d -> new CameraArray.Mount(d, input.getIntOr("ArmBottom", 0))).orElse(null);
        inside.clear();
        inside.addAll(input.read("InFrame", UUIDUtil.CODEC.listOf(0, 128)).orElse(List.of()));
        if (copper) plate = input.read("Plate", Plate.CODEC).orElse(Plate.NEW);
        else {
            shots.clear();
            shots.addAll(input.read("Album", Photograph.ALBUM).orElse(List.of()));
        }
    }

    private void tickets(ServerLevel server, boolean add) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (Math.abs(dx) + Math.abs(dz) <= 1) TICKETS.forceChunk(server, worldPosition,
                    (worldPosition.getX() >> 4) + dx, (worldPosition.getZ() >> 4) + dz, add, true);
        }
    }

    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (copper && level instanceof ServerLevel server) tickets(server, false);
        super.preRemoveSideEffects(pos, state);
    }

    static void tick(Level level, BlockPos pos, BlockState state, FieldCamera camera) {
        if (!(level instanceof ServerLevel server)) return;
        long now = level.getGameTime();
        if (camera.copper) {
            if (camera.plate.remaining() == 0) return;
            if (camera.started < 0) {
                camera.started = now;
                camera.tickets(server, true);
            }
            if (camera.remaining() == 0) {
                camera.plate = camera.current();
                camera.tickets(server, false);
                camera.setChanged();
                return;
            }
            if (now % 200 == 0) camera.setChanged();
        }
        if ((now + pos.asLong()) % 4 != 0) return;
        Direction front = state.getValue(FieldCameraBlock.FACING);
        if (!camera.copper) {
            if (!camera.ready(8)) {
                for (UUID id : camera.viewers.keySet()) {
                    if (server.getPlayerByUUID(id) instanceof ServerPlayer player)
                        PacketDistributor.sendToPlayer(player,
                                new CameraAlbum(pos, front, List.of(), true, List.of(), false, List.of()));
                }
                camera.viewers.clear();
                return;
            }
            camera.spend(8);
        }
        camera.observe(server, front);
    }

    private record Candidate(Mob mob, Vec3 local, double offset, boolean entering) {}

    void observe(ServerLevel server, Direction front) {
        Basis basis = Basis.of(front);
        Vec3 eye = Vec3.atCenterOf(worldPosition).add(basis.forward().scale(copper ? 0.01 : 0.51));
        double range = Photograph.RANGE;
        Vec3 edge = basis.forward().scale(range);
        Vec3 span = basis.right().scale(range * Photograph.HALF_X).add(basis.up().scale(range * Photograph.HALF_Y));
        var area = new AABB(eye, eye.add(edge)).inflate(Math.abs(span.x), Math.abs(span.y), Math.abs(span.z));
        var present = new HashSet<UUID>();
        var visible = new ArrayList<Candidate>();
        boolean trigger = false;
        for (Mob mob : server.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && !m.isInvisible())) {
            Vec3 center = mob.getBoundingBox().getCenter();
            Vec3 p = basis.local(center.subtract(eye));
            if (p.z <= 0.08 || p.z > range) continue;
            double offset = Math.max(Math.abs(p.x) / Photograph.HALF_X, Math.abs(p.y) / Photograph.HALF_Y) / p.z;
            if (offset > 1 || !server.hasChunksAt(BlockPos.min(BlockPos.containing(eye), mob.blockPosition()),
                    BlockPos.max(BlockPos.containing(eye), mob.blockPosition()))) continue;
            var ray = new ClipContext(eye, center, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty());
            if (server.clip(ray).getType() != HitResult.Type.MISS) continue;
            boolean entering = offset <= 0.55 && !inside.contains(mob.getUUID());
            present.add(mob.getUUID());
            visible.add(new Candidate(mob, p, offset, entering));
            trigger |= entering;
        }
        // Rearm only on leaving the entire frame. An animal at the edge can still walk into the centre.
        if (inside.retainAll(present)) setChanged();
        if (!viewers.isEmpty() && !trigger) updateViewers(server, front, null);
        if (!trigger) return;
        visible.sort(Comparator.comparing(Candidate::entering).reversed().thenComparingDouble(Candidate::offset));
        var subjects = new ArrayList<Subject>();
        for (var candidate : visible.subList(0, Math.min(16, visible.size()))) {
            var mob = candidate.mob;
            if (candidate.entering) inside.add(mob.getUUID());
            subjects.add(Subject.capture(mob, candidate.local, front, copper));
            mob.getPersistentData().putBoolean(SEEN, true);
        }
        var photo = new SceneCapture(server, worldPosition, front).capture(copper, plate.exposure(), subjects);
        if (copper) plate = new Plate(plate.remaining(), photo);
        else {
            if (shots.size() == Photograph.CAPACITY) shots.removeFirst();
            shots.add(photo);
            if (!viewers.isEmpty()) updateViewers(server, front, photo);
        }
        setChanged();
    }
}
