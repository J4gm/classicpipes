package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Item pipe that distributes items randomly. */
public class BonePipeEntity extends ItemPipeEntity {

    public BonePipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.BONE_PIPE_ENTITY, pos, state);
    }

    /**
     * @param state The block state of the pipe.
     * @param item The item to be routed.
     * @return The list of directions in which the given item can be sent.
     */
    protected List<Direction> getValidDirections(BlockState state, ItemInPipe item) {
        List<Direction> validDirections = new ArrayList<>();
        // Skip the direction that the item came from.
        Direction direction = MiscUtil.nextDirection(item.getFromDirection());
        // For each other direction, check if the pipe is connected to something and add it to the valid directions list if it is.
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
        List<Direction> validDirections = this.getValidDirections(state, item);
        // If there is at least one valid direction.
        if (!validDirections.isEmpty() && this.getLevel() != null) {
            int count = item.getStack().getCount();
            if (count == 1) {
                // If there is only one item, send it in a random direction.
                item.setTargetDirection(validDirections.get(this.getLevel().getRandom().nextInt(validDirections.size())));
                item.setEjecting(false);
            } else {
                // Map of how many items from the stack to send in each direction. Each direction initialised to zero.
                Map<Direction, Integer> routeMap = new HashMap<>();
                validDirections.forEach(direction -> routeMap.put(direction, 0));
                // Split stack randomly.
                for (int i = 0; i < count; i++) {
                    Direction direction = validDirections.get(this.getLevel().getRandom().nextInt(validDirections.size()));
                    routeMap.put(direction, routeMap.get(direction) + 1);
                }
                // Flag to check if the initial ItemInPipe has been routed yet.
                boolean inputRouted = false;
                // For each valid direction.
                for (Direction direction : validDirections) {
                    // Get the number of items that should be sent in that direction.
                    int routeCount = routeMap.get(direction);
                    if (routeCount > 0) {
                        if (!inputRouted) {
                            // Route the initial ItemInPipe first.
                            inputRouted = true;
                            item.setStack(item.getStack().copyWithCount(routeCount));
                            item.setTargetDirection(direction);
                            item.setEjecting(false);
                        } else {
                            // Create new ItemInPipe instances for any additional stacks.
                            this.queued.add(new ItemInPipe(item.getStack().copyWithCount(routeCount), item.getSpeed(), item.getProgress(), item.getFromDirection(), direction, false, item.getAge()));
                        }
                    }
                }
            }
        } else {
            // Eject item if there are no valid directions.
            item.setTargetDirection(item.getFromDirection().getOpposite());
            item.setEjecting(true);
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

}
