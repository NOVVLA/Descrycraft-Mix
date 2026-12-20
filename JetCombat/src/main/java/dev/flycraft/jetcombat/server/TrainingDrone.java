package dev.flycraft.jetcombat.server;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class TrainingDrone extends ReconDroneEntity {
    private int hits;
    private Vec3 courseStep = Vec3.ZERO;

    public TrainingDrone(EntityType<?> type, Level level) {
        super(type, level);
    }

    int recordHit() {
        if (++hits < PracticeRange.HITS_TO_CLEAR) level().broadcastEntityEvent(this, (byte) 2);
        return hits;
    }

    void courseStep(Vec3 displacement) { courseStep = displacement; }

    Vec3 courseStep() { return courseStep; }

    @Override
    public void tick() {
        if (level().isClientSide()) super.tick();
        else baseTick();
    }

    @Override
    public boolean isAttackDrone() { return true; }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) { return InteractionResult.FAIL; }
}
