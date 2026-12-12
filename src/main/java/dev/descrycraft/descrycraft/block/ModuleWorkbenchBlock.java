package dev.descrycraft.descrycraft.block;

import dev.descrycraft.descrycraft.menu.ModuleWorkbenchMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The bench a drone is opened up on.
 *
 * <p>Only {@code useWithoutItem} is overridden, and that covers both hands on its own: the default
 * {@code useItemOn} returns {@code PASS_TO_DEFAULT_BLOCK_INTERACTION}, which the caller reads as
 * "try the block itself". So the screen opens whether the player is holding a module, holding a
 * drone, or holding nothing at all - which is what a bench should do.
 */
public class ModuleWorkbenchBlock extends Block implements net.minecraft.world.level.block.EntityBlock {
    @Override public dev.descrycraft.descrycraft.power.PoweredBlock newBlockEntity(BlockPos pos, BlockState state) {
        return new dev.descrycraft.descrycraft.power.PoweredBlock(pos, state);
    }
    private final boolean server;

    public ModuleWorkbenchBlock(Properties properties) {
        this(properties, false);
    }

    public ModuleWorkbenchBlock(Properties properties, boolean server) {
        super(properties);
        this.server = server;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inventory, owner) -> new ModuleWorkbenchMenu(id, inventory,
                            net.minecraft.world.inventory.ContainerLevelAccess.create(level, pos), server),
                    Component.translatable(server ? "block.descrycraft.server" : "container.descrycraft.module_workbench")));
        }
        return InteractionResult.SUCCESS;
    }
}
