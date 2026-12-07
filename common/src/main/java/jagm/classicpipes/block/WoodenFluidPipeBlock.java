package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Basic fluid pipe.
 * @see FluidPipeEntity
 */
public class WoodenFluidPipeBlock extends FluidPipeBlock {

    public WoodenFluidPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidPipeEntity(ClassicPipes.FLUID_PIPE_ENTITY, pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.FLUID_PIPE_ENTITY ? FluidPipeEntity::tick : null;
    }

    @Override
    protected boolean canConnectToPipe(PipeBlock pipeBlock){
        // Does not connect to other wood types.
        return super.canConnectToPipe(pipeBlock) && (!(pipeBlock instanceof WoodenFluidPipeBlock) || pipeBlock == this);
    }

}
