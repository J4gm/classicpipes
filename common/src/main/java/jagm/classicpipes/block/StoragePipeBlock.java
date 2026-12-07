package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.StoragePipeEntity;
import jagm.classicpipes.network.ClientBoundThreeBoolsPayload;
import jagm.classicpipes.services.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Networked pipe combining the functions of a Matching Pipe and a Provider Pipe.
 * @see StoragePipeEntity
 */
public class StoragePipeBlock extends ContainerAdjacentNetworkedPipeBlock {

    public StoragePipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StoragePipeEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.STORAGE_PIPE_ENTITY ? StoragePipeEntity::tick : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (super.useWithoutItem(state, level, pos, player, hitResult).equals(InteractionResult.SUCCESS)) {
            return InteractionResult.SUCCESS;
        } else if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof StoragePipeEntity storagePipe) {
            // Open the menu if no previous interaction result was successful.
            Services.LOADER_SERVICE.openMenu(
                    (ServerPlayer) player,
                    storagePipe,
                    new ClientBoundThreeBoolsPayload(storagePipe.isDefaultRoute(), storagePipe.shouldMatchComponents(), storagePipe.shouldLeaveOne()),
                    ClientBoundThreeBoolsPayload.STREAM_CODEC
            );
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
        Direction facing = state.getValue(FACING).getDirection();
        if (level instanceof ServerLevel && facing != null && level.getBlockEntity(pos) instanceof StoragePipeEntity storagePipe && neighbor.equals(pos.relative(facing))) {
            // Schedule the storage pipe to update its cache next tick.
            storagePipe.updateCache();
        }
    }

}
