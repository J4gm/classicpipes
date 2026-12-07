package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.LapisFluidPipeBlock;
import jagm.classicpipes.util.FacingOrNone;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;

/** Fluid pipe that prioritises insertion into containers */
public class LapisFluidPipeEntity extends FluidPipeEntity {

    // Direction to be excluded from routing after a packet fails to enter a container.
    private Direction entryDirection;

    public LapisFluidPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.LAPIS_FLUID_PIPE_ENTITY, pos, state);
        this.entryDirection = Direction.DOWN;
    }

    @Override
    public void insertFluidPacket(Level level, FluidInPipe fluidPacket) {
        // Save the last direction from which a fluid packet entered the pipe.
        this.entryDirection = fluidPacket.getFromDirection();
        super.insertFluidPacket(level, fluidPacket);
    }

    @Override
    protected List<Direction> getValidDirections(BlockState state, FluidInPipe fluidPacket) {
        List<Direction> validDirections = new ArrayList<>();
        Direction facing = state.getValue(LapisFluidPipeBlock.FACING).getDirection();
        boolean attached = state.getValue(LapisFluidPipeBlock.FACING) != FacingOrNone.NONE;
        // If the pipe is facing a container and the packet didn't come from the direction of that container.
        if (attached && !fluidPacket.getFromDirection().equals(facing) && this.isPipeConnected(state, facing)) {
            // Attempt to route the packet into the adjacent container.
            validDirections.add(facing);
        } else {
            Direction direction = MiscUtil.nextDirection(fluidPacket.getFromDirection());
            // For each direction except the one the packet came from.
            for (int i = 0; i < 5; i++) {
                if (this.isPipeConnected(state, direction) && !direction.equals(this.entryDirection)) {
                    // Route the packet anywhere except the direction that packets are entering from.
                    validDirections.add(direction);
                }
                direction = MiscUtil.nextDirection(direction);
            }
            if (validDirections.isEmpty() && this.isPipeConnected(state, this.entryDirection) && attached) {
                // Route the packet back the way it came if there are no other options.
                validDirections.add(this.entryDirection);
            }
        }
        return validDirections;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        super.loadAdditional(valueInput);
        this.entryDirection = Direction.from3DDataValue(valueInput.getByteOr("entry_direction", (byte) 0));
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        valueOutput.putByte("entry_direction", (byte) this.entryDirection.get3DDataValue());
    }

}
