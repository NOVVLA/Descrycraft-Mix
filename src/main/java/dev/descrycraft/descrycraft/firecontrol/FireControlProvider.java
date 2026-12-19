package dev.descrycraft.descrycraft.firecontrol;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Implemented by weapon add-ons. Fire is called only after the camera session is validated. */
public interface FireControlProvider {
    Identifier id();
    List<FireControlEndpoint> discover(ServerPlayer operator, List<BlockPos> cameras);
    boolean fire(ServerLevel level, ServerPlayer operator, FireControlEndpoint endpoint, Vec3 target);
}
