package dev.descrycraft.descrycraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.descrycraft.descrycraft.server.SmokeClouds;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NodeEvaluator.class)
abstract class SmokeNodeMixin {
    @Shadow protected Mob mob;

    // Nodes belong to one path search, not the world's shared block/path-type cache.
    @ModifyReturnValue(method = "getNode(III)Lnet/minecraft/world/level/pathfinder/Node;", at = @At("RETURN"))
    private Node descrycraft$avoidCloud(Node node) {
        if (mob != null && SmokeClouds.blocksNode(mob, node.x, node.y, node.z)) node.closed = true;
        return node;
    }
}
