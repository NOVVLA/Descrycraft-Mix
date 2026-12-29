package dev.descrycraft.aiming.block;

import dev.descrycraft.aiming.ObservationAiming;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class MG15Entity extends BlockEntity {
    private int operator = -1;
    public int operator() { return operator; }
    public void operator(int id) {
        operator = id;
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    public float yaw(float angle) {
        float base = facing().toYRot();
        return base + Math.clamp(net.minecraft.util.Mth.wrapDegrees(angle - base), -42F, 42F);
    }
    public static float pitch(float angle) { return Math.clamp(angle, -24F, 15F); }

    public net.minecraft.world.phys.Vec3 pivot() {
        return net.minecraft.world.phys.Vec3.atCenterOf(worldPosition).add(0, .15, 0);
    }

    private long lastShot = Long.MIN_VALUE;

    public MG15Entity(BlockPos pos, BlockState state) {
        super(ObservationAiming.MG15_ENTITY.get(), pos, state);
    }
    public Direction facing() { return getBlockState().getValue(MG15Block.FACING); }
    public BlockPos feedPosition() { return worldPosition.relative(facing().getClockWise()); }
    public int rounds() {
        return level != null && level.getBlockEntity(feedPosition()) instanceof AmmoSupplyEntity supply
                ? supply.rounds() : 0;
    }
    public boolean shotReady(long tick) { return lastShot == Long.MIN_VALUE || tick - lastShot >= 2; }
    public void fired(long tick) {
        lastShot = tick;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }
    public long lastShot() { return lastShot; }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putLong("LastShot", lastShot == Long.MIN_VALUE ? -1 : lastShot);
        tag.putInt("Operator", operator);
        return tag;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putLong("LastShot", lastShot == Long.MIN_VALUE ? -1 : lastShot);
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        operator = in.getIntOr("Operator", -1);
        long tick = in.getLongOr("LastShot", -1);
        lastShot = tick < 0 ? Long.MIN_VALUE : tick;
    }
}
