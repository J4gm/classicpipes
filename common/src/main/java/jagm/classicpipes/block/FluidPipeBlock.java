package jagm.classicpipes.block;

import jagm.classicpipes.services.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Basic fluid pipe block. */
public abstract class FluidPipeBlock extends BooleanDirectionsPipeBlock {

    public FluidPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canConnect(Level level, BlockPos pipePos, Direction direction) {
        BlockPos neighbourPos = pipePos.relative(direction);
        // Check for a pipe connection.
        if (level.getBlockState(neighbourPos).getBlock() instanceof PipeBlock pipeBlock) {
            return canConnectToPipeBothWays(this, pipeBlock);
        }
        // Fluid pipes can only access fluid containers.
        return Services.LOADER_SERVICE.canAccessFluidContainer(level, neighbourPos, direction.getOpposite());
    }

    @Override
    protected boolean canConnectToPipe(PipeBlock pipeBlock){
        // Fluid pipes can only connect to other fluid pipes.
        return pipeBlock instanceof FluidPipeBlock;
    }

}
