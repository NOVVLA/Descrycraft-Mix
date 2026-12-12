package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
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
            var entries = ReconDroneEntity.fleet(owner).stream().filter(d -> d.level() == level)
                    .sorted(Comparator.comparing(ReconDroneEntity::isDestroyed)
                            .thenComparingDouble(d -> d.distanceToSqr(owner)))
                    .limit(8).map(d -> FleetPayload.Entry.of(d, owner)).toList();
            PacketDistributor.sendToPlayer(owner, new FleetPayload(entries));
            player.getCooldowns().addCooldown(player.getItemInHand(hand), 10);
        }
        return InteractionResult.SUCCESS;
    }
}
