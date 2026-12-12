package dev.descrycraft.descrycraft.block;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.item.BatteryItem;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModEntities;
import dev.descrycraft.descrycraft.server.PatrolEvents;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class LivensRack extends BlockEntity {
    private static final Map<ServerLevel, Set<BlockPos>> INDEX = new WeakHashMap<>();
    private UUID owner;
    private ItemStack cargo = ItemStack.EMPTY;

    public LivensRack(BlockPos pos, BlockState state) { super(ModBlocks.LIVENS_ENTITY.get(), pos, state); }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) INDEX.computeIfAbsent(server, k -> new HashSet<>()).add(worldPosition);
    }

    @Override public void onChunkUnloaded() {
        if (level instanceof ServerLevel server && INDEX.containsKey(server)) INDEX.get(server).remove(worldPosition);
        super.onChunkUnloaded();
    }

    @Override public void setRemoved() {
        if (level instanceof ServerLevel server && INDEX.containsKey(server)) INDEX.get(server).remove(worldPosition);
        super.setRemoved();
    }

    public void claim(Player player) {
        if (owner != null) return;
        owner = player.getUUID();
        setChanged();
    }

    public boolean loaded() { return !cargo.isEmpty(); }
    private Direction front() { return getBlockState().getValue(LivensBlock.FACING); }

    private void change(ItemStack stack) {
        cargo = stack;
        setChanged();
        level.setBlock(worldPosition, getBlockState().setValue(LivensBlock.LOADED, loaded()), 2);
    }

    public void load(Player player, ItemStack stack, Vec3 click) {
        if (!player.getUUID().equals(owner) || player.isSpectator() || loaded()) return;
        Vec3 offset = click.subtract(Vec3.atCenterOf(worldPosition));
        var battery = ReconDroneItem.batteryOf(stack);
        if (offset.y < 0 || offset.dot(front().getUnitVec3()) < 0.12 || !DroneModules.isDrone(stack)
                || !DroneModules.attackHull(stack) || !DroneModules.has(DroneModules.activeOf(stack), DroneModules.JET)
                || !(battery.getItem() instanceof BatteryItem pack) || pack.chargeOf(battery) <= 0) {
            player.sendOverlayMessage(Component.translatable("livens.descrycraft.load"));
            return;
        }
        change(stack.copyWithCount(1));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1, 0.7F);
    }

    public void take(Player player) {
        if (loaded() && player.getUUID().equals(owner) && !player.isSpectator()) {
            var stack = cargo;
            change(ItemStack.EMPTY);
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        }
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.storeNullable("Owner", UUIDUtil.CODEC, owner);
        if (loaded()) out.store("Cargo", ItemStack.CODEC, cargo);
    }

    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        owner = in.read("Owner", UUIDUtil.CODEC).orElse(null);
        cargo = in.read("Cargo", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }

    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel server && loaded()) Block.popResource(server, pos, cargo);
        cargo = ItemStack.EMPTY;
        super.preRemoveSideEffects(pos, state);
    }

    // Recompute on demand so removing a bridge immediately splits a group.
    public static List<LivensRack> unlocked(ServerPlayer player) {
        var level = player.level();
        var seen = new HashSet<BlockPos>();
        List<LivensRack> best = List.of();
        double closest = 128 * 128;
        for (var root : INDEX.getOrDefault(level, Set.of())) {
            if (seen.contains(root) || root.distToCenterSqr(player.position()) > closest) continue;
            var pending = new ArrayDeque<BlockPos>();
            pending.add(root);
            var group = new ArrayList<LivensRack>();
            boolean powered = false;
            double distance = Double.MAX_VALUE;
            while (!pending.isEmpty()) {
                var pos = pending.removeFirst();
                if (!seen.add(pos) || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(ModBlocks.LIVENS.get())
                        || !(level.getBlockEntity(pos) instanceof LivensRack rack) || !player.getUUID().equals(rack.owner)) continue;
                powered |= level.hasNeighborSignal(pos);
                distance = Math.min(distance, pos.distToCenterSqr(player.position()));
                group.add(rack);
                for (var face : Direction.Plane.HORIZONTAL) pending.add(pos.relative(face));
            }
            if (powered && distance <= closest) {
                best = group;
                closest = distance;
            }
        }
        return best;
    }

    public static int launch(ServerPlayer player, Vec3 mark) {
        var level = player.level();
        int count = 0;
        var sounds = new ArrayList<BlockPos>();
        for (var rack : unlocked(player)) {
            if (rack.isRemoved() || !rack.loaded()) continue;
            var drone = ModEntities.ATTACK_DRONE.get().create(level, EntitySpawnReason.COMMAND);
            if (drone == null) continue;
            drone.setOwner(player);
            drone.setBattery(ReconDroneItem.batteryOf(rack.cargo));
            drone.setModules(DroneModules.of(rack.cargo));
            drone.setModulesOff(DroneModules.offOf(rack.cargo));
            drone.loadJet(rack.cargo);
            drone.loadSurvey(rack.cargo);
            var pos = rack.worldPosition;
            var forward = rack.front().getUnitVec3();
            Vec3 exit = Vec3.atCenterOf(pos).add(0, 0.58, 0).add(forward.scale(0.36));
            drone.setPos(exit);
            if (!drone.jet() || !level.noBlockCollision(drone, drone.getBoundingBox())
                    || !drone.planRackFlight(level, mark) || !level.addFreshEntity(drone)) continue;
            rack.change(ItemStack.EMPTY);
            count++;
            sounds.add(pos);
            FlashBlock.light(level, pos.above(), 5);
            level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 6, 0.62F);
            AABB zone = new AABB(exit, exit.add(forward.scale(1.4)).add(0,1.4,0)).inflate(0.38);
            for (var mob : level.getEntitiesOfClass(LivingEntity.class, zone)) {
                if (!mob.isSpectator() && !(mob instanceof Player p && p.getAbilities().invulnerable)) mob.kill(level);
            }
        }
        for (BlockPos pos : sounds) PatrolEvents.noise(level, pos);
        return count;
    }
}
