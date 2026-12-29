package dev.descrycraft.aiming.block;

import dev.descrycraft.aiming.AmmoComponents;
import dev.descrycraft.aiming.ObservationAiming;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class AmmoSupplyEntity extends BlockEntity {
    public static final int CRATE_CAPACITY = 1200, BELT_CAPACITY = 100;
    private int rounds = -1;

    public AmmoSupplyEntity(BlockPos pos, BlockState state) {
        super(ObservationAiming.AMMO_ENTITY.get(), pos, state);
    }

    public int rounds() {
        if (rounds < 0) rounds = ((AmmoSupplyBlock) getBlockState().getBlock()).capacity();
        return rounds;
    }

    public boolean consume() {
        if (rounds() <= 0) return false;
        change(-1);
        return true;
    }

    public boolean reload() {
        if (capacity() != CRATE_CAPACITY || rounds() + BELT_CAPACITY > capacity()) return false;
        change(BELT_CAPACITY);
        return true;
    }

    private void change(int delta) {
        rounds += delta;
        setChanged();
        if (level instanceof ServerLevel server)
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        rounds = Math.clamp(components.getOrDefault(AmmoComponents.SUPPLY.get(), capacity()), 0, capacity());
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(AmmoComponents.SUPPLY.get(), rounds());
    }

    private int capacity() { return ((AmmoSupplyBlock) getBlockState().getBlock()).capacity(); }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt("Rounds", rounds());
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("Rounds", rounds());
    }

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        rounds = Math.clamp(input.getIntOr("Rounds", capacity()), 0, capacity());
    }

    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel server) {
            var stack = new ItemStack(state.is(ObservationAiming.AMMO_BOX.get())
                    ? ObservationAiming.AMMO_BOX_ITEM.get() : ObservationAiming.LOOSE_BELT_ITEM.get());
            stack.set(AmmoComponents.SUPPLY.get(), rounds());
            Block.popResource(server, pos, stack);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
