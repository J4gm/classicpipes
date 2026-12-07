package jagm.classicpipes.blockentity;

import jagm.classicpipes.block.ContainerAdjacentNetworkedPipeBlock;
import jagm.classicpipes.block.NetworkedPipeBlock;
import jagm.classicpipes.inventory.container.Filter;
import jagm.classicpipes.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.*;

/** Base class for all networked pipe block entities. */
public abstract class NetworkedPipeEntity extends RoundRobinPipeEntity {

    // Map of item stacks and the precalculated directions they should be sent from this block.
    private final Map<ItemStack, ScheduledRoute> routingSchedule;
    // The pipe network that this networked pipe belongs to.
    private PipeNetwork network;
    // True if this pipe should be responsible for ticking the network and saving the network's additional data.
    private boolean controller;
    /**
     * Position of the network controller, only used for syncing this information to the client for the purposes of rendering information in debug mode.
     * In all other situations, use {@code PipeNetwork#getPos} instead.
     */
    public BlockPos syncedNetworkPos;

    public NetworkedPipeEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState state) {
        super(blockEntityType, pos, state);
        this.routingSchedule = new HashMap<>();
        this.network = null;
        this.controller = false;
        this.syncedNetworkPos = this.getBlockPos();
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        super.tickServer(level, pos, state);
        if (!this.routingSchedule.isEmpty()) {
            // Remove expired precalculated routes.
            Iterator<ItemStack> iterator = this.routingSchedule.keySet().iterator();
            while (iterator.hasNext()) {
                ScheduledRoute route = this.routingSchedule.get(iterator.next());
                route.tick();
                if (route.timedOut()) {
                    iterator.remove();
                    this.setChanged();
                }
            }
        }
        if (this.isController()) {
            // Tick the network.
            this.getNetwork().tick(level);
        }
    }

    @Override
    protected void initialiseNetworking(ServerLevel level, BlockState state, BlockPos pos) {
        if (this.isController() && this.hasNetwork()) {
            // Send the network to linked networked pipes.
            this.distributeNetwork(level, this.getBlockPos(), new HashSet<>(), this.getNetwork());
        }
        super.initialiseNetworking(level, state, pos);
    }

    /**
     * Assign a network to this pipe, then recursively distribute that network to all linked networked pipes.
     * @param level The current level.
     * @param pos The position of this block.
     * @param visited The set of pipes already visited.
     * @param network The network being distributed.
     * @return The updated visited set of pipes.
     */
    protected Set<NetworkedPipeEntity> distributeNetwork(ServerLevel level, BlockPos pos, Set<NetworkedPipeEntity> visited, PipeNetwork network) {
        // Skip if this pipe has already been visited, to prevent loops.
        if (visited.contains(this)) {
            return visited;
        }
        // Otherwise add this to the visited set.
        visited.add(this);
        // Distribute the network to linked networked pipes and update the visited set.
        for (Direction direction : this.networkDistances.keySet()) {
            BlockPos nextPos = this.networkDistances.get(direction).a();
            if (level.getBlockEntity(nextPos) instanceof NetworkedPipeEntity nextPipe) {
                visited = nextPipe.distributeNetwork(level, nextPos, visited, network);
            }
        }
        // Check if this is the controller.
        this.setController(pos.equals(network.getPos()));
        // Set the network.
        this.setNetwork(network, level);
        // Return the new visited set.
        return visited;
    }

    @Override
    protected List<Direction> getValidDirections(BlockState state, ItemInPipe item) {
        List<Direction> validDirections = new ArrayList<>();
        // Prefer linked directions to unlinked ones when reverting to default behaviour.
        Direction direction = MiscUtil.nextDirection(item.getFromDirection());
        for (int i = 0; i < 5; i++) {
            if (state.getValue(NetworkedPipeBlock.PROPERTY_BY_DIRECTION.get(direction)).equals(NetworkedPipeBlock.ConnectionState.LINKED)) {
                validDirections.add(direction);
            }
            direction = MiscUtil.nextDirection(direction);
        }
        if (validDirections.isEmpty()) {
            return super.getValidDirections(state, item);
        } else {
            return validDirections;
        }
    }

    @Override
    public void routeItem(BlockState state, ItemInPipe item) {
        // Failsafe in case this doesn't have a network for some reason.
        if (!this.hasNetwork()) {
            super.routeItem(state, item);
            return;
        }
        // Skip routing if this item already has a precalculated route.
        if (!this.checkRoutingSchedule(item) && this.getLevel() instanceof ServerLevel serverLevel) {
            // The list of networked pipes that this item could be sent to.
            List<NetworkedPipeEntity> validTargets = new ArrayList<>();
            // A requested item corresponding to the item being routed, if such a request exists.
            RequestedItem thisRequestedItem = null;
            // A list of leftover stacks that need to be rerouted later because they're not actively being used for something by the network.
            List<ItemInPipe> spareItems = new ArrayList<>();
            // Check requested items to see if the item has been actively requested anywhere.
            for (RequestedItem requestedItem : this.getNetwork().getRequestedItems()) {
                // If the requested item matches the given item.
                if (requestedItem.matches(item, true) && this.getLevel() != null) {
                    // Get the target that this item should be sent to.
                    NetworkedPipeEntity target = requestedItem.getTarget(this.getLevel());
                    if (target != null) {
                        // If there is more of the item than requested.
                        if (item.getStack().getCount() > requestedItem.getAmountRemaining()) {
                            // Split the stack and mark surplus items to be rerouted later.
                            spareItems.add(item.copyWithCount(item.getStack().getCount() - requestedItem.getAmountRemaining()));
                            item.getStack().setCount(requestedItem.getAmountRemaining());
                        }
                        // Store the requested item, so it can be updated later.
                        thisRequestedItem = requestedItem;
                        // The item will be routed to the requested location.
                        validTargets.add(target);
                        // Don't need to check for any more requested items.
                        break;
                    }
                }
            }
            // Check stocking pipes to see if any of them want the item.
            if (validTargets.isEmpty()) {
                for (StockingPipeEntity stockingPipe : this.network.getStockingPipes()) {
                    for (ItemStack stack : stockingPipe.getMissingItemsCache()) {
                        if (stack.is(item.getStack().getItem()) && (!stockingPipe.shouldMatchComponents() || ItemStack.isSameItemSameComponents(stack, item.getStack()))) {
                            // Get the number of this item that are already on their way to the stocking pipe.
                            int alreadyRequested = stockingPipe.getAlreadyRequested(stack);
                            // If the stocking pipe still wants more of this item.
                            if (alreadyRequested < stack.getCount()) {
                                // Calculate if there will be any of the item left over after the stocking pipe has taken what it wants.
                                int surplus = item.getStack().getCount() - stack.getCount() + alreadyRequested;
                                if (surplus > 0) {
                                    // Split the stack and mark surplus items to be rerouted later.
                                    spareItems.add(item.copyWithCount(surplus));
                                    item.getStack().setCount(stack.getCount() - alreadyRequested);
                                }
                                // The item will be routed to the stocking pipe.
                                validTargets.add(stockingPipe);
                            }
                            // Don't need to check the remainder of the stocking pipe filter.
                            break;
                        }
                    }
                }
            }
            // Check matching pipes to see if any of them want the item.
            if (validTargets.isEmpty()) {
                for (MatchingPipe matchingPipe : this.network.getMatchingPipes()) {
                    if (matchingPipe.matches(item.getStack())) {
                        // The item will be routed to the matching pipe.
                        validTargets.add(matchingPipe.getAsPipe());
                    }
                }
            }
            // Check routing pipes to see if any of them want the item.
            if (validTargets.isEmpty()) {
                // Store results for prioritising direct item matching.
                Map<Filter.MatchingResult, List<RoutingPipeEntity>> matchPriority = new HashMap<>();
                matchPriority.put(Filter.MatchingResult.ITEM, new ArrayList<>());
                matchPriority.put(Filter.MatchingResult.TAG, new ArrayList<>());
                matchPriority.put(Filter.MatchingResult.MOD, new ArrayList<>());
                // Check which routing pipes match the item.
                for (RoutingPipeEntity routingPipe : this.network.getRoutingPipes()) {
                    Filter.MatchingResult result = routingPipe.canRouteItemHere(item.getStack());
                    if (result.matches && routingPipe.itemCanFit(item.getStack())) {
                        matchPriority.get(result).add(routingPipe);
                    }
                }
                // Prioritise routing pipes that match the item directly over routing pipes that have tags matching the item.
                if (!matchPriority.get(Filter.MatchingResult.ITEM).isEmpty()) {
                    validTargets.addAll(matchPriority.get(Filter.MatchingResult.ITEM));
                } else if (!matchPriority.get(Filter.MatchingResult.TAG).isEmpty()) {
                    validTargets.addAll(matchPriority.get(Filter.MatchingResult.TAG));
                } else if (!matchPriority.get(Filter.MatchingResult.MOD).isEmpty()) {
                    validTargets.addAll(matchPriority.get(Filter.MatchingResult.MOD));
                }
            }
            // Add the default routes if the item was not routed anywhere else.
            if (validTargets.isEmpty()) {
                for (NetworkedPipeEntity defaultRoutePipe : this.network.getDefaultRoutes()) {
                    // Check the default route's adjacent container(s) can accept the item.
                    if (!(defaultRoutePipe instanceof OverflowHandlingPipe overflowingPipe) || overflowingPipe.itemCanFit(item.getStack())) {
                        // The item will be routed to the default route.
                        validTargets.add(defaultRoutePipe);
                    }
                }
            }
            // Handle the item if it has arrived at its target.
            if (validTargets.contains(this) && state.getBlock() instanceof NetworkedPipeBlock networkedBlock) {
                List<Direction> validDirections = new ArrayList<>();
                if (networkedBlock instanceof ContainerAdjacentNetworkedPipeBlock && state.getValue(ContainerAdjacentNetworkedPipeBlock.FACING) != FacingOrNone.NONE) {
                    // The item should be sent into the adjacent container.
                    validDirections.add(state.getValue(ContainerAdjacentNetworkedPipeBlock.FACING).getDirection());
                } else {
                    for (Direction direction : Direction.values()) {
                        if (this.isPipeConnected(state, direction) && !networkedBlock.isLinked(state, direction) && (!(this instanceof RoutingPipeEntity routingPipe) || routingPipe.itemCanFit(item.getStack(), direction))) {
                            // The item should be sent in an unlinked direction.
                            validDirections.add(direction);
                        }
                    }
                }
                if (validDirections.isEmpty() || this instanceof RecipePipeEntity) {
                    // Mark the item for ejection if there are no unlinked directions or if this is a recipe pipe.
                    // Ejecting from a recipe pipe causes the recipe pipe to hold the items if they're an ingredient in its recipe.
                    item.setEjecting(true);
                    item.setTargetDirection(item.getFromDirection().getOpposite());
                } else {
                    // Send the item down one of the valid directions.
                    item.setEjecting(false);
                    item.setTargetDirection(validDirections.get(serverLevel.getRandom().nextInt(validDirections.size())));
                }
                // Update the item request if applicable.
                if (thisRequestedItem != null) {
                    // Calculate how to split the stack according to what is needed by the item request.
                    int remaining = thisRequestedItem.getAmountRemaining();
                    int leftover = item.getStack().getCount() - remaining;
                    // Reduce the size of the item request according to how much has arrived.
                    thisRequestedItem.arrived(item.getStack().getCount());
                    // Remove the item request if it has been fulfilled.
                    if (thisRequestedItem.isDelivered()) {
                        this.getNetwork().removeRequestedItem(thisRequestedItem);
                    }
                    // Mark any surplus to be rerouted.
                    if (leftover > 0) {
                        item.setStack(item.getStack().copyWithCount(remaining));
                        spareItems.add(item.copyWithCount(leftover));
                    }
                }
            } else if (!validTargets.isEmpty()) {
                // If the item has not arrived at its target, calculate and schedule a path through the network to its target.
                this.schedulePath(serverLevel, item, validTargets.get(serverLevel.getRandom().nextInt(validTargets.size())));
                this.checkRoutingSchedule(item);
            } else {
                // If the item has no target and no available default routes, eject the item.
                item.setEjecting(true);
            }
            // Route spare items. This is down here because it has to happen after the item request is updated.
            for (ItemInPipe spareItem : spareItems) {
                this.queued.add(spareItem);
                this.routeItem(state, spareItem);
            }
        }
    }

    private boolean checkRoutingSchedule(ItemInPipe item) {
        Iterator<ItemStack> iterator = this.routingSchedule.keySet().iterator();
        while (iterator.hasNext()) {
            ItemStack stack = iterator.next();
            // If there is a precalculated route for this item.
            if (ItemStack.isSameItemSameComponents(stack, item.getStack()) && stack.getCount() == item.getStack().getCount()) {
                // Send the item down that route and delete the schedule.
                item.setEjecting(false);
                item.setTargetDirection(this.routingSchedule.get(stack).getDirection());
                iterator.remove();
                return true;
            }
        }
        return false;
    }

    /**
     * Schedule the direction a particular stack should be sent when it reaches this junction.
     * @param stack The stack to be routed.
     * @param direction The direction to send the stack.
     */
    public void schedule(ItemStack stack, Direction direction) {
        this.routingSchedule.put(stack, new ScheduledRoute(direction));
    }

    /**
     * Calculate and schedule the shortest path from this pipe to a target pipe in the network.
     * @param level The current level.
     * @param item The item to be routed.
     * @param target The target pipe's block entity.
     */
    public void schedulePath(ServerLevel level, ItemInPipe item, NetworkedPipeEntity target) {
        // A* search algorithm.
        Map<NetworkedPipeEntity, Tuple<NetworkedPipeEntity, Direction>> cameFrom = new HashMap<>();
        Map<NetworkedPipeEntity, Integer> gScore = new HashMap<>();
        gScore.put(this, 0);
        Map<NetworkedPipeEntity, Integer> fScore = new HashMap<>();
        fScore.put(this, 0);
        PriorityQueue<NetworkedPipeEntity> openSet = new PriorityQueue<>(Comparator.comparingInt(fScore::get));
        openSet.add(this);
        while (!openSet.isEmpty()) {
            NetworkedPipeEntity current = openSet.poll();
            if (current == target) {
                // Backtrack through the completed route and schedule the item's path.
                while (cameFrom.containsKey(current)) {
                    Tuple<NetworkedPipeEntity, Direction> tuple = cameFrom.get(current);
                    current = tuple.a();
                    current.schedule(item.getStack(), tuple.b());
                    current.setChanged();
                    level.sendBlockUpdated(current.getBlockPos(), current.getBlockState(), current.getBlockState(), 2);
                }
            }
            for (Direction side : current.networkDistances.keySet()) {
                Tuple<BlockPos, Integer> tuple = current.networkDistances.get(side);
                if (level.getBlockEntity(tuple.a()) instanceof NetworkedPipeEntity neighbour) {
                    int newScore = gScore.get(current) + tuple.b();
                    if (!gScore.containsKey(neighbour) || newScore < gScore.get(neighbour)) {
                        cameFrom.put(neighbour, new Tuple<>(current, side));
                        gScore.put(neighbour, newScore);
                        fScore.put(neighbour, newScore + this.worldPosition.distChessboard(neighbour.worldPosition));
                        if (!openSet.contains(neighbour)) {
                            openSet.add(neighbour);
                        }
                    }
                }
            }
        }
    }

    /**
     * Set the network of this pipe, and add this pipe to the network.
     * @param network The network.
     * @param level The current level.
     */
    public void setNetwork(PipeNetwork network, ServerLevel level) {
        if (network != null) {
            network.addPipe(this);
        }
        this.network = network;
        this.setChanged();
        if (level != null) {
            level.sendBlockUpdated(this.getBlockPos(), this.getBlockState(), this.getBlockState(), 2);
        }
    }

    public PipeNetwork getNetwork() {
        return this.network;
    }

    /**
     * @return True if this pipe's network is not null.
     */
    public boolean hasNetwork() {
        return this.network != null;
    }

    public void setController(boolean controller) {
        this.controller = controller;
    }

    public boolean isController() {
        return this.controller;
    }

    /**
     * Remove this pipe from its network, then set its network to null.
     * @param level The current level.
     */
    public void disconnect(ServerLevel level) {
        this.setController(false);
        this.routingSchedule.clear();
        if (this.hasNetwork()) {
            this.getNetwork().removePipe(level, this);
        }
        this.setNetwork(null, level);
    }

    /**
     * Check if this pipe is still physically linked to the provided network.
     * @param network The network to check this belongs to.
     * @param level The current level.
     * @param thisPos The position of this pipe.
     * @param visited The visited set of pipes.
     * @return True if this networked pipe is linked to the controller pipe of its network, plus the updated visited set.
     */
    public Tuple<Boolean, Set<NetworkedPipeEntity>> stillLinkedToNetwork(PipeNetwork network, ServerLevel level, BlockPos thisPos, Set<NetworkedPipeEntity> visited) {
        // Skip if already visited.
        if (visited.contains(this)) {
            return new Tuple<>(false, visited);
        }
        // Add to visited set.
        visited.add(this);
        // Return true if this is the controller pipe.
        if (network.getPos().equals(thisPos)) {
            return new Tuple<>(true, visited);
        }
        // Recursively check adjacent linked pipes to see if they are the controller.
        for (Direction direction : this.networkDistances.keySet()) {
            BlockPos nextPos = this.networkDistances.get(direction).a();
            if (level.getBlockEntity(nextPos) instanceof NetworkedPipeEntity nextPipe) {
                Tuple<Boolean, Set<NetworkedPipeEntity>> tuple = nextPipe.stillLinkedToNetwork(network, level, nextPos, visited);
                visited = tuple.b();
                if (tuple.a()) {
                    return tuple;
                }
            }
        }
        // Return false if the controller was never found.
        return new Tuple<>(false, visited);
    }

    /**
     * Find a network that this pipe is physically linked to.
     * @param level The current level.
     * @param thisPos The position of this pipe.
     * @param visited The visited set of pipes.
     * @return A linked pipe network if found, otherwise null, plus the updated visited set of pipes.
     */
    public Tuple<PipeNetwork, Set<NetworkedPipeEntity>> findLinkedNetwork(ServerLevel level, BlockPos thisPos, Set<NetworkedPipeEntity> visited) {
        // Skip if already visited.
        if (visited.contains(this)) {
            return new Tuple<>(null, visited);
        }
        // Add to visited set.
        visited.add(this);
        // If this is the controller pipe of its own network, return this pipe's network.
        if (this.hasNetwork() && this.getNetwork().getPos().equals(thisPos)) {
            return new Tuple<>(this.getNetwork(), visited);
        }
        // Recursively check adjacent linked pipes to find a network controller.
        for (Direction direction : this.networkDistances.keySet()) {
            BlockPos nextPos = this.networkDistances.get(direction).a();
            if (level.getBlockEntity(nextPos) instanceof NetworkedPipeEntity nextPipe) {
                Tuple<PipeNetwork, Set<NetworkedPipeEntity>> tuple = nextPipe.findLinkedNetwork(level, nextPos, visited);
                visited = tuple.b();
                if (tuple.a() != null) {
                    return tuple;
                }
            }
        }
        // Return null if no network was found.
        return new Tuple<>(null, visited);
    }

    /**
     * Disconnect all physically linked pipes from their networks, if they have one.
     * @param level The current level.
     * @param visited The visited set of pipes.
     * @return The updated visited set of pipes.
     */
    public Set<NetworkedPipeEntity> disconnectAllLinked(ServerLevel level, Set<NetworkedPipeEntity> visited) {
        // Skip if already visited.
        if (visited.contains(this)) {
            return visited;
        }
        // Add this to the visited set.
        visited.add(this);
        // Disconnect this pipe from its network.
        this.disconnect(level);
        // Recursively disconnect all linked pipes from their networks.
        for (Direction direction : this.networkDistances.keySet()) {
            BlockPos nextPos = this.networkDistances.get(direction).a();
            if (level.getBlockEntity(nextPos) instanceof NetworkedPipeEntity nextPipe) {
                visited = nextPipe.disconnectAllLinked(level, visited);
            }
        }
        // Return the updated visited set.
        return visited;
    }

    /**
     * Check if this pipe has become unlinked from its network, or if there are new pipes that need to be linked to its network, and update the network accordingly.
     * @param level The current level.
     * @param pos The position of this pipe.
     * @param isLinked True if something new became linked to this pipe, otherwise false.
     */
    public void networkChanged(ServerLevel level, BlockPos pos, boolean isLinked) {
        if (this.hasNetwork()) {
            // If something became unlinked from this pipe.
            if (!isLinked) {
                // If not linked to a network, create and distribute a new network.
                if (!this.stillLinkedToNetwork(this.getNetwork(), level, pos, new HashSet<>()).a()) {
                    this.disconnectAllLinked(level, new HashSet<>());
                    this.distributeNetwork(level, pos, new HashSet<>(), new PipeNetwork(pos));
                }
                // If still linked to network, nothing needs to be done.
            } else {
                // If something new became linked to this pipe, distribute this pipe's network to any newly connected networked pipes.
                this.distributeNetwork(level, pos, new HashSet<>(), this.getNetwork());
            }
        } else {
            // Search for a network.
            PipeNetwork network = this.findLinkedNetwork(level, pos, new HashSet<>()).a();
            if (network != null) {
                // If a network was found, connect this pipe to it.
                this.setNetwork(network, level);
                this.setController(network.getPos().equals(pos));
            } else {
                // If no network was found, create and distribute a new network.
                this.distributeNetwork(level, pos, new HashSet<>(), new PipeNetwork(pos));
            }
        }
    }

    @Override
    public void setRemoved() {
        if (this.getLevel() instanceof ServerLevel serverLevel) {
            this.disconnect(serverLevel);
        }
        super.setRemoved();
    }

    @Override
    public short getTargetSpeed() {
        return ItemInPipe.SPEED_LIMIT;
    }

    @Override
    public short getAcceleration() {
        return ItemInPipe.DEFAULT_ACCELERATION * 64;
    }

    /**
     * @return True if this pipe is a default route.
     */
    public boolean isDefaultRoute() {
        return false;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        super.loadAdditional(valueInput);
        this.routingSchedule.clear();
        this.setController(valueInput.getBooleanOr("controller", false));
        // Load network data if this pipe is the network controller.
        if (this.isController()) {
            this.network = new PipeNetwork(this.getBlockPos(), SortingMode.fromByte(valueInput.getByteOr("sorting_mode", (byte) 1)));
            ValueInput.TypedInputList<RequestedItem> requestedItems = valueInput.listOrEmpty("requested_items", RequestedItem.CODEC);
            for (RequestedItem requestedItem : requestedItems) {
                this.network.addRequestedItem(requestedItem);
            }
            this.syncedNetworkPos = this.getBlockPos();
        } else {
            this.syncedNetworkPos = valueInput.read("synced_network_pos", BlockPos.CODEC).orElse(this.getBlockPos());
        }
        ValueInput.TypedInputList<ItemStackWithSlot> routingList = valueInput.listOrEmpty("routing_schedule", ItemStackWithSlot.CODEC);
        for (ItemStackWithSlot slotStack : routingList) {
            this.routingSchedule.put(slotStack.stack(), new ScheduledRoute(Direction.from3DDataValue(slotStack.slot())));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        valueOutput.putBoolean("controller", this.isController());
        // Save network data if this pipe is the network controller.
        if (this.hasNetwork() && this.isController()) {
            valueOutput.putByte("sorting_mode", this.getNetwork().getSortingMode().getValue());
            ValueOutput.TypedOutputList<RequestedItem> requestedItems = valueOutput.list("requested_items", RequestedItem.CODEC);
            for (RequestedItem requestedItem : this.getNetwork().getRequestedItems()) {
                if (!requestedItem.isDelivered()) {
                    requestedItems.add(requestedItem);
                }
            }
        }
        valueOutput.store("synced_network_pos", BlockPos.CODEC, this.hasNetwork() ? this.network.getPos() : this.getBlockPos());
        ValueOutput.TypedOutputList<ItemStackWithSlot> routingList = valueOutput.list("routing_schedule", ItemStackWithSlot.CODEC);
        for (ItemStack stack : this.routingSchedule.keySet()) {
            routingList.add(new ItemStackWithSlot(this.routingSchedule.get(stack).getDirection().get3DDataValue(), stack));
        }
    }

}
