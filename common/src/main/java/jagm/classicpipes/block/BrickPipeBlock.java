package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.RoundRobinPipeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Item pipe that only connects to other item pipes, not to containers.
 * @see RoundRobinPipeEntity
 */
public class BrickPipeBlock extends BooleanDirectionsPipeBlock {

    public BrickPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RoundRobinPipeEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.BASIC_PIPE_ENTITY ? RoundRobinPipeEntity::tick : null;
    }

    @Override
    protected boolean canConnect(Level level, BlockPos pipePos, Direction direction) {
        // Only connects to other item pipes.
        if (level.getBlockState(pipePos.relative(direction)).getBlock() instanceof PipeBlock pipeBlock) {
            // Test that pipe connection is valid.
            return canConnectToPipeBothWays(this, pipeBlock);
        }
        return false;
    }

}
