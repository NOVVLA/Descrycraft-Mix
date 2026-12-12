package dev.descrycraft.descrycraft.power;

import dev.descrycraft.descrycraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;

public class PoweredBlock extends BlockEntity {
    public final SimpleEnergyHandler buffer = new SimpleEnergyHandler(16000, 512, 0) {
        @Override protected void onEnergyChanged(int previous) { setChanged(); }
    };

    public PoweredBlock(BlockPos pos, BlockState state) {
        this(ModBlocks.POWER_ENTITY.get(), pos, state);
    }

    protected PoweredBlock(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public boolean ready(int cost) { return !Power.enabled() || buffer.getAmountAsInt() >= cost; }

    public void spend(int cost) {
        if (Power.enabled()) buffer.set(buffer.getAmountAsInt() - cost);
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("StoredFE", buffer.getAmountAsInt());
    }

    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        buffer.set(Math.clamp(in.getIntOr("StoredFE", 0), 0, buffer.getCapacityAsInt()));
    }
}
