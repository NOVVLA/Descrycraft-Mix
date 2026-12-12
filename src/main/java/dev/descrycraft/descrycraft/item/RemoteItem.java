package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.block.LaunchBox;
import dev.descrycraft.descrycraft.power.Power;
import dev.descrycraft.descrycraft.network.FleetPayload;
import java.util.Comparator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

public final class RemoteItem extends Item {
    public RemoteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer owner && !player.isSpectator()) {
            if (Power.enabled()) {
                var stack = player.getItemInHand(hand);
                int energy = Power.stored(stack);
                if (energy < 50) { Power.warn(player); return InteractionResult.FAIL; }
                Power.set(stack, energy - 50);
            }
            open(owner);
            player.getCooldowns().addCooldown(player.getItemInHand(hand), 10);
        }
        return InteractionResult.SUCCESS;
    }

    public static void open(ServerPlayer owner) {
        var box = LaunchBox.find(owner);
        var entries = ReconDroneEntity.fleet(owner).stream().filter(d -> d.level() == owner.level())
                .sorted(Comparator.comparing(ReconDroneEntity::isDestroyed)
                        .thenComparingInt(d -> d.swarm.leader().getId())
                        .thenComparingInt(d -> d.swarm.leader() == d ? 0 : 1))
                .limit(8).map(d -> FleetPayload.Entry.of(d, owner)).toList();
        PacketDistributor.sendToPlayer(owner, box == null ? new FleetPayload(entries)
                : new FleetPayload(entries, box.getBlockPos(), box.total()));
    }
}
