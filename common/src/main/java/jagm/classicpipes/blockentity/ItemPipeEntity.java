package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.NetworkedPipeBlock;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.Tuple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Base class for all item pipe entities. */
public abstract class ItemPipeEntity extends PipeEntity implements WorldlyContainer {

    /** List of items in this pipe. */
    protected final List<ItemInPipe> contents;
    /** List of items to be added to this pipe next tick. */
    protected final List<ItemInPipe> queued;
    /** Map of the distance to, and position of, the nearest networked pipe in a given direction. */
    public final Map<Direction, Tuple<BlockPos, Integer>> networkDistances;
    // Flag determining whether the network distances should be recalculated.
    private boolean networkingInitialised = false;
    // Track tick each item was added to prevent double ticking between pipes.
    private final Map<ItemInPipe, Long> tickAdded;

    public ItemPipeEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.contents = new ArrayList<>();
        this.queued = new ArrayList<>();
        this.networkDistances = new HashMap<>();
        this.tickAdded = new HashMap<>();
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        boolean sendBlockUpdate = false;
        // Calculate network distances if necessary.
        if (!this.networkingInitialised) {
            this.initialiseNetworking(level, state, pos); // sets changed
            this.networkingInitialised = true;
            sendBlockUpdate = true;
        }
        // Skip this tick if nothing's going on.
        if (!this.isEmpty()) {
            // Use an iterator so items can be deleted on the fly.
            ListIterator<ItemInPipe> iterator = this.contents.listIterator();
            while (iterator.hasNext()) {
                ItemInPipe item = iterator.next();
                // Skip this tick if the item was added during this game tick; prevents double-ticking of an item moving between two pipes.
                if (this.tickAdded.containsKey(item)) {
                    if (this.tickAdded.get(item) == level.getGameTime()) {
                        continue;
                    }
                    this.tickAdded.remove(item);
                }
                // Update item's progress.
                item.move(this.getTargetSpeed(), this.getAcceleration());
                // Delete item if it's been in the pipe for too long.
                if (item.getAge() > ItemInPipe.DESPAWN_AGE) {
                    iterator.remove();
                    sendBlockUpdate = true;
                    continue;
                }
                // Handle items that should be ejected.
                if (item.getProgress() >= ItemInPipe.HALFWAY) {
                    if (item.isEjecting()) {
                        iterator.remove();
                        this.eject(level, pos, item);
                        sendBlockUpdate = true;
                        continue;
                    }
                }
                // Handle items that have reached the end of the pipe.
                if (item.getProgress() >= ItemInPipe.PIPE_LENGTH) {
                    Direction direction = item.getTargetDirection();
                    if (Services.LOADER_SERVICE.handleItemInsertion(this, level, pos, state, item)) {
                        iterator.remove();
                    } else if (this instanceof OverflowHandlingPipe overflowingPipe) {
                        // Inform the network that this container is full of this type of item, so it doesn't try to route more items here.
                        overflowingPipe.markCannotFit(item.getStack(), direction);
                    }
                    sendBlockUpdate = true;
                }
            }
            // Add any queued items created by bounce back routing etc.
            this.addQueuedItems(level, false);
        }
        // Update if anything changed that the client needs to know about.
        if (sendBlockUpdate) {
            level.sendBlockUpdated(pos, state, state, 2);
        }
    }

    @Override
    public void tickClient(Level level, BlockPos pos) {
        // Skip this tick if nothing is going on.
        if (!this.isEmpty()) {
            ListIterator<ItemInPipe> iterator = this.contents.listIterator();
            while (iterator.hasNext()) {
                ItemInPipe item = iterator.next();
                // Skip this tick if the item was added during this game tick; prevents double-ticking of an item moving between two pipes.
                if (this.tickAdded.containsKey(item)) {
                    if (this.tickAdded.get(item) == level.getGameTime()) {
                        continue;
                    }
                    this.tickAdded.remove(item);
                }
                // Update item's progress.
                item.move(this.getTargetSpeed(), this.getAcceleration());
                // Handle items that have reached the end of the pipe.
                if (item.getProgress() >= ItemInPipe.PIPE_LENGTH) {
                    // Handle pipe transitions and item routing on the client side to ensure everything looks smooth.
                    // Ejection and container insertion can be handled by the server.
                    BlockPos nextPos = pos.relative(item.getTargetDirection());
                    if (level.getBlockEntity(nextPos) instanceof ItemPipeEntity nextPipe) {
                        item.resetProgress(item.getTargetDirection().getOpposite());
                        nextPipe.insertPipeItem(level, item);
                        iterator.remove();
                    } else if (item.getProgress() >= ItemInPipe.PIPE_LENGTH * 2) {
                        // Failsafe preventing a visual bug in situations where the client misses an update from the server.
                        iterator.remove();
                    }
                }
            }
        }
    }

    /**
     * Insert an item into this pipe and handle its routing.
     * @param level The current level.
     * @param item The item to insert.
     */
    public void insertPipeItem(Level level, ItemInPipe item) {
        this.queued.add(item);
        this.routeItem(item);
        this.addQueuedItems(level, true);
    }

    /**
     * Add items from the queue to the contents. This must not be called while any iteration of contents could be happening.
     * @param level The current level.
     * @param waitForNextTick True if double ticks need to be handled for this item.
     */
    public void addQueuedItems(Level level, boolean waitForNextTick) {
        for (ItemInPipe item : this.queued) {
            this.contents.add(item);
            if (waitForNextTick) {
                this.tickAdded.put(item, level.getGameTime());
            }
        }
        this.setChanged();
        this.queued.clear();
    }

    /**
     * Update the target direction and ejection state of an item travelling through this pipe, splitting it into multiple items if necessary.
     * After using this method, always call {@code addQueuedItems} once you have finished iterating over the pipe contents.
     * @param state The current block state.
     * @param item The item to be routed.
     */
    public abstract void routeItem(BlockState state, ItemInPipe item);

    /**
     * Update the target direction and ejection state of an item travelling through this pipe, splitting it into multiple items if necessary.
     * After using this method, always call {@code addQueuedItems} once you have finished iterating over the pipe contents.
     * @param item The item to be routed.
     */
    public final void routeItem(ItemInPipe item) {
        routeItem(this.getBlockState(), item);
    }

    /**
     * @return True if the pipe, when connected in two directions, can route items in both directions unconditionally.
     */
    protected boolean canJoinNetwork() {
        return true;
    }

    @Override
    protected void update(ServerLevel level, BlockState state, BlockPos pos, Direction direction, boolean wasConnected) {
        if (!this.isEmpty()) {
            // Use an iterator so items can be deleted on the fly.
            ListIterator<ItemInPipe> iterator = this.contents.listIterator();
            while (iterator.hasNext()) {
                ItemInPipe item = iterator.next();
                if (!wasConnected || (item.getTargetDirection() == direction && item.getFromDirection() != direction && item.getProgress() < ItemInPipe.HALFWAY)) {
                    // Reroute items if the target direction is no longer available or if new directions are available.
                    this.routeItem(state, item);
                } else if ((item.getFromDirection() == direction && item.getProgress() < ItemInPipe.HALFWAY) || (item.getTargetDirection() == direction && item.getProgress() >= ItemInPipe.HALFWAY)) {
                    // Drop items onto the ground if they were in a side of the pipe that is no longer connected.
                    iterator.remove();
                    item.drop(level, pos);
                }
            }
            // Add any queued items created by routing.
            this.addQueuedItems(level, false);
        }
        // Remove the record of the distance and position of the next networked pipe in this direction if the connection no longer exists.
        if (wasConnected) {
            this.networkDistances.remove(direction);
        }
        // Check other directions to see if any of them also need to be removed.
        boolean flaggedChange = false;
        for (Direction otherDirection : Direction.values()) {
            if (!this.isPipeConnected(state, otherDirection)) {
                this.networkDistances.remove(otherDirection);
                // Update the network if this is a networked pipe.
                if (this instanceof NetworkedPipeEntity networkedPipe && !flaggedChange) {
                    networkedPipe.networkChanged(level, pos, false);
                    flaggedChange = true;
                }
            }
        }
        // Recalculate all network distances.
        for (Direction otherDirection : Direction.values()) {
            BlockPos nextPos = pos.relative(otherDirection);
            if (this.isPipeConnected(state, otherDirection) && level.getBlockEntity(nextPos) instanceof ItemPipeEntity nextPipe) {
                this.updateNetworking(level, state, pos, nextPipe, nextPos, otherDirection, new HashSet<>(), true);
            }
        }
        this.setChanged();
        level.sendBlockUpdated(pos, state, state, 2);
    }

    /**
     * Calculate the distances to the nearest networked pipe in each direction, and update other pipes encountered during the search.
     * @param level The current level.
     * @param state The current block state.
     * @param pos The position of this pipe.
     */
    protected void initialiseNetworking(ServerLevel level, BlockState state, BlockPos pos) {
        // Track which blocks have been visited to prevent getting stuck in loops.
        Set<Tuple<BlockPos, Direction>> visited = new HashSet<>();
        for (Direction direction : Direction.values()) {
            BlockPos nextPos = pos.relative(direction);
            if (this.isPipeConnected(state, direction) && level.getBlockEntity(nextPos) instanceof ItemPipeEntity nextPipe) {
                // Update the network distances in each connected direction.
                visited = this.updateNetworking(level, state, pos, nextPipe, nextPos, direction, visited, false);
            } else {
                // Remove data in this direction if there is no pipe there.
                this.networkDistances.remove(direction);
            }
        }
        this.setChanged();
    }

    // Recursively search a pipe network in a given direction to determine distances to networked pipes.
    private Set<Tuple<BlockPos, Direction>> updateNetworking(ServerLevel level, BlockState state, BlockPos pos, ItemPipeEntity nextPipe, BlockPos nextPos, Direction nextDirection, Set<Tuple<BlockPos, Direction>> visited, boolean triggerNetworkChanges) {

        // Skip if this block has already been visited.
        for (Tuple<BlockPos, Direction> tuple : visited) {
            if (tuple.a().equals(pos) && tuple.b().equals(nextDirection)) {
                return visited;
            }
        }
        // Otherwise add this block to the visited set.
        visited.add(new Tuple<>(pos, nextDirection));

        // Update the next pipe according to what's going on with this pipe.
        if (this instanceof NetworkedPipeEntity && nextPipe.canJoinNetwork()) {
            // Inform the next pipe that it is adjacent to a networked pipe.
            nextPipe.networkDistances.put(nextDirection.getOpposite(), new Tuple<>(pos, 1));
        } else {
            boolean hasNetworkConnection = false;
            // A regular pipe can only connect two networked pipes if it does not contain a junction, i.e. if it has fewer than three connections.
            if (this.countConnections(state) < 3) {
                for (Direction direction : this.networkDistances.keySet()) {
                    if (!direction.equals(nextDirection) && nextPipe.canJoinNetwork()) {
                        // Inform the next pipe that it is adjacent to a pipe linked to a networked pipe, and update its network distances accordingly.
                        Tuple<BlockPos, Integer> tuple = this.networkDistances.get(direction);
                        nextPipe.networkDistances.put(nextDirection.getOpposite(), new Tuple<>(tuple.a(), tuple.b() + 1));
                        hasNetworkConnection = true;
                    }
                }
            }
            if (!hasNetworkConnection) {
                // If this is a junction or not linked to any networked pipes, inform the next pipe that there isn't a link in this direction.
                nextPipe.networkDistances.remove(nextDirection.getOpposite());
            }
        }

        // Update this pipe according to what's going on with the next pipe.
        if (nextPipe instanceof NetworkedPipeEntity && this.canJoinNetwork()) {
            // This pipe is right next to a networked pipe.
            this.networkDistances.put(nextDirection, new Tuple<>(nextPos, 1));
        } else {
            boolean hasNetworkConnection = false;
            // A regular pipe can only connect two networked pipes if it does not contain a junction, i.e. if it has fewer than three connections.
            if (nextPipe.countConnections(nextPipe.getBlockState()) < 3) {
                for (Direction direction : nextPipe.networkDistances.keySet()) {
                    if (!direction.equals(nextDirection.getOpposite()) && this.canJoinNetwork()) {
                        // The next pipe is linked to a networked pipe, so this pipe's network distances can be updated accordingly.
                        Tuple<BlockPos, Integer> tuple = nextPipe.networkDistances.get(direction);
                        this.networkDistances.put(nextDirection, new Tuple<>(tuple.a(), tuple.b() + 1));
                        hasNetworkConnection = true;
                    }
                }
            }
            if (!hasNetworkConnection) {
                // If the next pipe is a junction or not linked to any networked pipes, there is no link in this direction.
                this.networkDistances.remove(nextDirection);
            }
            for (Direction direction : Direction.values()) {
                // Prevent searching back the way we came.
                if (!direction.equals(nextDirection.getOpposite())) {
                    BlockPos anotherPos = nextPos.relative(direction);
                    if (nextPipe.isPipeConnected(nextPipe.getBlockState(), direction) && level.getBlockEntity(anotherPos) instanceof ItemPipeEntity anotherPipe) {
                        // Recursively call this method, update the visited set of pipes.
                        visited = nextPipe.updateNetworking(level, nextPipe.getBlockState(), nextPos, anotherPipe, anotherPos, direction, visited, triggerNetworkChanges);
                    } else {
                        // If there is no pipe in that direction then there is no link in that direction.
                        nextPipe.networkDistances.remove(direction);
                    }
                }
            }
        }

        // Update this pipe's block state if it is a networked pipe.
        if (this instanceof NetworkedPipeEntity networkedPipe && state.getBlock() instanceof NetworkedPipeBlock networkedBlock) {
            boolean wasLinked = networkedBlock.isLinked(state, nextDirection);
            boolean isLinked = this.networkDistances.containsKey(nextDirection);
            if (wasLinked != isLinked && triggerNetworkChanges) {
                // Update the network if something changed.
                networkedPipe.networkChanged(level, pos, isLinked);
            }
            // Update the linked state of the block.
            level.setBlock(pos, networkedBlock.setLinked(state, nextDirection, isLinked), 3);
        }

        // Update the next pipe's block state if it is a networked pipe.
        if (nextPipe instanceof NetworkedPipeEntity networkedPipe && networkedPipe.getBlockState().getBlock() instanceof NetworkedPipeBlock networkedBlock) {
            boolean wasLinked = networkedBlock.isLinked(networkedPipe.getBlockState(), nextDirection.getOpposite());
            boolean isLinked = networkedPipe.networkDistances.containsKey(nextDirection.getOpposite());
            if (wasLinked != isLinked && triggerNetworkChanges) {
                // Update the network if something changed.
                networkedPipe.networkChanged(level, nextPos, isLinked);
            }
            // Update the linked state of the block.
            level.setBlock(nextPos, networkedBlock.setLinked(networkedPipe.getBlockState(), nextDirection.getOpposite(), isLinked), 3);
        }

        // Flag changes and sent them to the client.
        this.setChanged();
        level.sendBlockUpdated(pos, state, state, 2);
        nextPipe.setChanged();
        level.sendBlockUpdated(nextPos, nextPipe.getBlockState(), nextPipe.getBlockState(), 2);
        // Return updated visited set.
        return visited;

    }

    /**
     * Code to run when an item is ejected from a pipe.
     * @param level The current level.
     * @param pos The block position of the pipe.
     * @param item The item being ejected.
     */
    public void eject(ServerLevel level, BlockPos pos, ItemInPipe item) {
        if (!item.getStack().isEmpty()) {
            // The block offset vector where the item should be spawned, depending on which direction it's travelling.
            Vec3 offset = new Vec3(
                    item.getTargetDirection() == Direction.WEST ? 0.125F : (item.getTargetDirection() == Direction.EAST ? 0.875F : 0.5F),
                    item.getTargetDirection() == Direction.DOWN ? 0.0F : (item.getTargetDirection() == Direction.UP ? 0.75F : 0.375F),
                    item.getTargetDirection() == Direction.NORTH ? 0.125F : (item.getTargetDirection() == Direction.SOUTH ? 0.875F : 0.5F)
            );
            // The item entity.
            ItemEntity ejectedItem = new ItemEntity(level, pos.getX() + offset.x, pos.getY() + offset.y, pos.getZ() + offset.z, item.getStack());
            // The speed at which the item should be ejected.
            float v = (float) item.getSpeed() / ItemInPipe.PIPE_LENGTH;
            // Set the velocity vector of the ejected item.
            ejectedItem.setDeltaMovement(
                    item.getTargetDirection() == Direction.WEST ? -v : (item.getTargetDirection() == Direction.EAST ? v : 0.0F),
                    item.getTargetDirection() == Direction.DOWN ? -v : (item.getTargetDirection() == Direction.UP ? v : 0.0F),
                    item.getTargetDirection() == Direction.NORTH ? -v : (item.getTargetDirection() == Direction.SOUTH ? v : 0.0F)
            );
            ejectedItem.setDefaultPickUpDelay();
            // Spawn the item.
            level.addFreshEntity(ejectedItem);
            level.playSound(ejectedItem, pos, ClassicPipes.PIPE_EJECT_SOUND, SoundSource.BLOCKS);
        }
    }

    /**
     * Drop items from the pipe into the world.
     * @param serverLevel The current level.
     * @param pos The position of the pipe.
     */
    public void dropItems(ServerLevel serverLevel, BlockPos pos) {
        for (ItemInPipe item : this.contents) {
            item.drop(serverLevel, pos);
        }
    }

    public List<ItemInPipe> getContents() {
        return this.contents;
    }

    /**
     * Insert an item stack into a given side of the pipe.
     * @param side The side to insert into.
     * @param stack The stack to insert.
     */
    public void setItem(Direction side, ItemStack stack) {
        if (this.getLevel() instanceof ServerLevel serverLevel && !stack.isEmpty()) {
            ItemInPipe item = new ItemInPipe(stack, side, side.getOpposite());
            this.insertPipeItem(serverLevel, item);
            serverLevel.sendBlockUpdated(this.getBlockPos(), this.getBlockState(), this.getBlockState(), 2);
        }
        this.setChanged();
    }

    @Override
    public int getComparatorOutput() {
        // Count the number of stacks in the pipe.
        return Math.min(15, this.getContents().size());
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.clearContent();
        this.networkDistances.clear();
        this.tickAdded.clear();
        super.loadAdditional(valueInput);
        ValueInput.TypedInputList<ItemInPipe> itemsList = valueInput.listOrEmpty("items", ItemInPipe.CODEC);
        itemsList.forEach(this.contents::add);
        for (Direction direction : Direction.values()) {
            BlockPos pos = valueInput.read(direction.getName() + "_pos", BlockPos.CODEC).orElse(BlockPos.ZERO);
            valueInput.getInt(direction.getName() + "_distance").ifPresent(distance -> this.networkDistances.put(direction, new Tuple<>(pos, distance)));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        ValueOutput.TypedOutputList<ItemInPipe> itemsList = valueOutput.list("items", ItemInPipe.CODEC);
        for (ItemInPipe item : this.contents) {
            if (!item.getStack().isEmpty()) {
                itemsList.add(item);
            }
        }
        for (Direction direction : this.networkDistances.keySet()) {
            Tuple<BlockPos, Integer> tuple = this.networkDistances.get(direction);
            valueOutput.store(direction.getName() + "_pos", BlockPos.CODEC, tuple.a());
            valueOutput.putInt(direction.getName() + "_distance", tuple.b());
        }
    }

    // WorldlyContainer methods.

    @Override
    public void clearContent() {
        this.contents.clear();
    }

    @Override
    public int getContainerSize() {
        // Each of the six input directions pretends to be a slot.
        return 6;
    }

    @Override
    public boolean isEmpty() {
        return this.contents.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        // Items can never be pulled from pipes.
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        this.setItem(Direction.from3DDataValue(slot), stack);
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public int[] getSlotsForFace(Direction direction) {
        return new int[] {direction.get3DDataValue()};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return this.isPipeConnected(this.getBlockState(), direction) && slot == direction.get3DDataValue();
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return false;
    }

}
