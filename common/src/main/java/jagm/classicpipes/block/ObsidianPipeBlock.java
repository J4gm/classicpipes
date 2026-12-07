package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.ObsidianFluidPipeEntity;
import jagm.classicpipes.blockentity.ObsidianPipeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fluid pipe that deletes fluids.
 * @see ObsidianFluidPipeEntity
 */
public class ObsidianPipeBlock extends BooleanDirectionsPipeBlock {

    public ObsidianPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ObsidianPipeEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.OBSIDIAN_PIPE_ENTITY ? ObsidianPipeEntity::tick : null;
    }

    @Override
    protected boolean canConnectToPipe(PipeBlock pipeBlock){
        // Does not connect to other obsidian pipes.
        return pipeBlock != this;
    }

}
