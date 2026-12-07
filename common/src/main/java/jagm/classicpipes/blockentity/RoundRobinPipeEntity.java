package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Item pipe that routes items in a round-robin fashion by default. */
public class RoundRobinPipeEntity extends ItemPipeEntity {

    /** The next direction that an item should be sent. */
    protected Direction nextDirection;

    public RoundRobinPipeEntity(BlockPos pos, BlockState state) {
        this(ClassicPipes.BASIC_PIPE_ENTITY, pos, state);
    }

    public RoundRobinPipeEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState state) {
        super(blockEntityType, pos, state);
        this.nextDirection = Direction.DOWN;
    }

    /**
     * Update the next direction according to which directions are valid.
     * @param validDirections The list of valid directions.
     */
    protected void updateRoundRobin(List<Direction> validDirections) {
        if (!validDirections.isEmpty()) {
            do {
                this.nextDirection = MiscUtil.nextDirection(this.nextDirection);
            } while (!validDirections.contains(this.nextDirection));
        }
    }

    /**
     * @param state The block state of the pipe.
     * @param item The item to be routed.
     * @return The list of directions in which the given item can be sent.
     */
    protected List<Direction> getValidDirections(BlockState state, ItemInPipe item) {
        List<Direction> validDirections = new ArrayList<>();
        Direction direction = MiscUtil.nextDirection(item.getFromDirection());
        for (int i = 0; i < 5; i++) {
            if (this.isPipeConnected(state, direction)) {
                validDirections.add(direction);
            }
            direction = MiscUtil.nextDirection(direction);
        }
        return validDirections;
    }

    @Override
    public void routeItem(BlockState state, ItemInPipe item) {
        // Get valid directions.
        List<Direction> validDirections = this.getValidDirections(state, item);
        if (validDirections.size() == 1) {
            // If there is only one valid direction then sent the item that way.
            item.setTargetDirection(validDirections.getFirst());
            item.setEjecting(false);
        } else if (validDirections.isEmpty() || this.nextDirection == null) {
            // If there are no valid directions then mark the item for ejection.
            item.setTargetDirection(item.getFromDirection().getOpposite());
            item.setEjecting(true);
        } else {
            // Make sure the next direction is a valid direction.
            if (!validDirections.contains(this.nextDirection)) {
                this.updateRoundRobin(validDirections);
            }
            int count = item.getStack().getCount();
            if (count == 1) {
                // Send the item in the next direction.
                item.setTargetDirection(this.nextDirection);
                item.setEjecting(false);
                this.updateRoundRobin(validDirections);
            } else {
                // Map of how many items from the stack to send in each direction. Each direction initialised to zero.
                Map<Direction, Integer> routeMap = new HashMap<>();
                validDirections.forEach(direction -> routeMap.put(direction, 0));
                // For each item in the stack, cycle through the valid directions and assign an item to that direction.
                for (int i = 0; i < count; i++) {
                    routeMap.put(this.nextDirection, routeMap.get(this.nextDirection) + 1);
                    this.updateRoundRobin(validDirections);
                }
                // Flag to check if the initial item has been routed.
                boolean inputRouted = false;
                // For each valid direction.
                for (Direction direction : validDirections) {
                    // Get the number of items that should be sent in that direction.
                    int routeCount = routeMap.get(direction);
                    if (routeCount > 0) {
                        if (!inputRouted) {
                            // Route the initial item first.
                            inputRouted = true;
                            item.setStack(item.getStack().copyWithCount(routeCount));
                            item.setTargetDirection(direction);
                            item.setEjecting(false);
                        } else {
                            // Create new pipe items for any additional stacks.
                            this.queued.add(new ItemInPipe(item.getStack().copyWithCount(routeCount), item.getSpeed(), item.getProgress(), item.getFromDirection(), direction, false, item.getAge()));
                        }
                    }
                }
            }
        }
    }

    @Override
    public short getTargetSpeed() {
        return ItemInPipe.DEFAULT_SPEED;
    }

    @Override
    public short getAcceleration() {
        return ItemInPipe.DEFAULT_ACCELERATION;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        super.loadAdditional(valueInput);
        this.nextDirection = Direction.from3DDataValue(valueInput.getByteOr("next_direction", (byte) 0));
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        valueOutput.putByte("next_direction", (byte) this.nextDirection.get3DDataValue());
    }

}
