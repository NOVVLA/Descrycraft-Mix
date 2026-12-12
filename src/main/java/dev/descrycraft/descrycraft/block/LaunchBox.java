package dev.descrycraft.descrycraft.block;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.BatteryItem;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModEntities;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class LaunchBox extends dev.descrycraft.descrycraft.power.PoweredBlock {
    private final NonNullList<ItemStack> slots = NonNullList.withSize(4, ItemStack.EMPTY);
    private UUID owner;
    private UUID group = UUID.randomUUID();

    public LaunchBox(BlockPos pos, BlockState state) {
        super(ModBlocks.LAUNCH_ENTITY.get(), pos, state);
    }

    public void claim(Player player) {
        if (owner != null) return;
        owner = player.getUUID();
        for (BlockPos p : List.of(worldPosition.above(), worldPosition.below())) {
            if (level.getBlockEntity(p) instanceof LaunchBox other && other.owns(player)) group = other.group;
        }
        setChanged();
    }

    public boolean owns(@Nullable Player player) {
        return player != null && !player.isSpectator() && player.getUUID().equals(owner);
    }

    private LaunchBox adjacent(BlockPos p) {
        return level.getBlockEntity(p) instanceof LaunchBox other && group.equals(other.group)
                && owner != null && owner.equals(other.owner) ? other : this;
    }

    public int count() {
        return (int) slots.stream().filter(s -> !s.isEmpty()).count();
    }

    public int total() {
        LaunchBox bottom = adjacent(worldPosition.below());
        LaunchBox top = adjacent(worldPosition.above());
        return bottom.count() + (bottom == top ? 0 : top.count());
    }

    public void insert(Player player, ItemStack stack) {
        if (!owns(player) || !DroneModules.isDrone(stack)) return;
        int index = 0;
        while (index < slots.size() && !slots.get(index).isEmpty()) index++;
        if (index == slots.size()) {
            player.sendOverlayMessage(Component.translatable("fleet.descrycraft.full"));
            return;
        }
        slots.set(index, stack.copyWithCount(1));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        changed(player);
    }

    public void take(Player player) {
        if (!owns(player)) return;
        for (int i = slots.size() - 1; i >= 0; --i) {
            if (slots.get(i).isEmpty()) continue;
            player.getInventory().placeItemBackInInventory(slots.set(i, ItemStack.EMPTY), Prediction.SERVER_ONLY);
            break;
        }
        changed(player);
    }

    private void changed(Player player) {
        setChanged();
        player.sendOverlayMessage(Component.translatable("fleet.descrycraft.stored", count(), total()));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable("Owner", UUIDUtil.CODEC, owner);
        output.store("Group", UUIDUtil.CODEC, group);
        ContainerHelper.saveAllItems(output, slots);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        owner = input.read("Owner", UUIDUtil.CODEC).orElse(null);
        group = input.read("Group", UUIDUtil.CODEC).orElseGet(UUID::randomUUID);
        slots.clear();
        ContainerHelper.loadAllItems(input, slots);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel server) {
            for (ItemStack stack : slots) if (!stack.isEmpty()) Block.popResource(server, pos, stack);
            slots.clear();
        }
        super.preRemoveSideEffects(pos, state);
    }

    private static int range() {
        return (int) Math.clamp(ReconDroneEntity.maxLinkRange(), 16, 128);
    }

    public boolean visible(ServerPlayer player) {
        if (!owns(player) || player.level() != level || isRemoved()) return false;
        Vec3 eye = player.getEyePosition();
        if (worldPosition.distToCenterSqr(eye) > range() * range()) return false;
        BlockPos from = player.blockPosition();
        if (!level.hasChunksAt(Math.min(from.getX(), worldPosition.getX()), Math.min(from.getZ(), worldPosition.getZ()),
                Math.max(from.getX(), worldPosition.getX()), Math.max(from.getZ(), worldPosition.getZ()))) return false;
        var hit = level.clip(new ClipContext(eye, Vec3.atCenterOf(worldPosition), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(worldPosition);
    }

    /** Prefer the visible stack closest to the crosshair. Never load chunks to locate boxes. */
    public static @Nullable LaunchBox find(ServerPlayer player) {
        var source = player.level().getChunkSource();
        int r = (range() + 15) / 16;
        var chunk = player.chunkPosition();
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
        double best = -Double.MAX_VALUE;
        LaunchBox selected = null;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            var loaded = source.getChunkNow(chunk.x() + dx, chunk.z() + dz);
            if (loaded == null) continue;
            for (var entity : loaded.getBlockEntities().values()) {
                if (!(entity instanceof LaunchBox box) || !box.owns(player)) continue;
                Vec3 delta = Vec3.atCenterOf(box.worldPosition).subtract(eye);
                double score = look.dot(delta.normalize()) - 0.0001 * delta.length();
                if (score > best && box.visible(player)) {
                    best = score;
                    selected = box;
                }
            }
        }
        return selected;
    }

    public int launch(ServerPlayer player, boolean all) {
        if (!visible(player)) return 0;
        ServerLevel server = player.level();
        LaunchBox lower = adjacent(worldPosition.below()), upper = adjacent(worldPosition.above());
        var boxes = lower == upper ? List.of(lower) : List.of(lower, upper);
        Vec3 exit = Vec3.atCenterOf(upper.worldPosition).add(0, 0.56, 0);
        int free = ReconDroneEntity.MAX_DEPLOYED - (int) ReconDroneEntity.fleet(player).stream()
                .filter(d -> !d.isDestroyed()).count();
        int launched = 0;
        for (var box : boxes) for (int i = 0; i < box.slots.size(); i++) {
            if (launched >= free) return launched;
            ItemStack stack = box.slots.get(i);
            if (!DroneModules.isDrone(stack)) continue;
            var pack = ReconDroneItem.batteryOf(stack);
            if (!(pack.getItem() instanceof BatteryItem battery) || battery.chargeOf(pack) <= 0) continue;
            var type = DroneModules.attackHull(stack) ? ModEntities.ATTACK_DRONE : ModEntities.RECON_DRONE;
            var drone = type.get().create(server, EntitySpawnReason.SPAWN_ITEM_USE);
            if (drone == null) continue;
            drone.setOwner(player);
            drone.setModules(DroneModules.of(stack));
            drone.setModulesOff(DroneModules.offOf(stack));
            drone.setBattery(pack);
            drone.loadJet(stack);
            drone.loadSurvey(stack);
            if (!place(server, drone, exit, player.getYRot())) return launched;
            if (!box.ready(200)) {
                dev.descrycraft.descrycraft.power.Power.warn(player);
                return launched;
            }
            drone.swarm.join(group, server.getGameTime());
            if (!server.addFreshEntity(drone)) return launched;
            box.spend(200);
            box.slots.set(i, ItemStack.EMPTY);
            box.setChanged();
            launched++;
            if (!all) return launched;
        }
        return launched;
    }

    private static boolean place(ServerLevel level, ReconDroneEntity drone, Vec3 exit, float yaw) {
        for (int i = 0; i <= 8; ++i) {
            double angle = i * Math.PI / 4;
            Vec3 offset = i == 0 ? Vec3.ZERO : new Vec3(1.55 * Math.sin(angle), 0, 1.55 * Math.cos(angle));
            Vec3 pos = exit.add(offset);
            drone.snapTo(pos.x, pos.y, pos.z, yaw, 0);
            var bounds = drone.getBoundingBox();
            var path = bounds.expandTowards(offset.scale(-1));
            if (bounds.maxY > level.getMaxY() || !level.getWorldBorder().isWithinBounds(BlockPos.containing(pos))
                    || !level.hasChunksAt(BlockPos.containing(path.minX, path.minY, path.minZ),
                    BlockPos.containing(path.maxX, path.maxY, path.maxZ)) || !level.noCollision(drone, path)
                    || !level.getEntitiesOfClass(ReconDroneEntity.class, bounds).isEmpty()) continue;
            return true;
        }
        return false;
    }
}
