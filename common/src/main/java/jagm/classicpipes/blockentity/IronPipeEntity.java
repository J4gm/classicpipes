package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.IronPipeBlock;
import jagm.classicpipes.util.ItemInPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Item pipe that routes items in a single direction. */
public class IronPipeEntity extends ItemPipeEntity {

    public IronPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.IRON_PIPE_ENTITY, pos, state);
    }

    @Override
    public void routeItem(BlockState state, ItemInPipe item) {
        item.setEjecting(false);
        item.setTargetDirection(state.getValue(IronPipeBlock.FACING));
    }

    @Override
    protected boolean canJoinNetwork() {
        // Iron pipes only permit travel in one direction, so they are unsuitable for networks.
        return false;
    }

    @Override
    public short getTargetSpeed() {
        return ItemInPipe.DEFAULT_SPEED;
    }

    @Override
    public short getAcceleration() {
        return ItemInPipe.DEFAULT_ACCELERATION;
    }

}
