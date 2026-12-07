package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.FluidWithData;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.*;

/** Base class for all fluid pipe block entities. */
public class FluidPipeEntity extends PipeEntity {

    /** Maximum capacity of fluid pipes in millibuckets. */
    public static final int CAPACITY = 1000;
    /** Minimum size of a fluid packet in millibuckets before it will not be divided any further. */
    public static final int MIN_PACKET_SIZE = 20;
    // Maximum amount that the render width of the fluid can change in one tick is a quarter-pixel.
    private static final float MAX_RENDER_WIDTH_CHANGE = 1.0F / 64.0F;

    /** The fluid currently held in this pipe. */
    protected FluidWithData fluid;
    /** List of fluid packets held in this pipe. */
    protected final List<FluidInPipe> contents;
    /** List of fluid packets to be added to this pipe next tick. */
    protected final List<FluidInPipe> queued;
    // Track tick each fluid packet was added to prevent double ticking between pipes.
    private final Map<FluidInPipe, Long> tickAdded;
    /** Used on client only; target width of the rendered fluid cuboids in the pipe by the end of the current tick. */
    public float targetRenderWidth;
    /** Used on client only; width of the rendered fluid cuboids during the previous tick. */
    public float lastRenderWidth;
    /** Used on client only; sides of the pipe where a side fluid cuboid should not be rendered. */
    public boolean[] skipRenderingSide = new boolean[6];

    public FluidPipeEntity(BlockPos pos, BlockState state) {
        this(ClassicPipes.FLUID_PIPE_ENTITY, pos, state);
    }

    public FluidPipeEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.contents = new ArrayList<>();
        this.queued = new ArrayList<>();
        this.tickAdded = new HashMap<>();
        this.fluid = new FluidWithData(Fluids.EMPTY, Services.LOADER_SERVICE.emptyFluidData());
        Arrays.fill(this.skipRenderingSide, true);
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        boolean sendBlockUpdate = false;
        // Skip this tick if nothing's going on.
        if (!this.contents.isEmpty()) {
            // Use an iterator so packets can be deleted on the fly.
            ListIterator<FluidInPipe> iterator = this.contents.listIterator();
            while (iterator.hasNext()) {
                FluidInPipe fluidPacket = iterator.next();
                // Skip this tick if the packet was added during this game tick; prevents double-ticking of a packet moving between two pipes.
                if (this.tickAdded.containsKey(fluidPacket)) {
                    if (this.tickAdded.get(fluidPacket) == level.getGameTime()) {
                        continue;
                    }
                    this.tickAdded.remove(fluidPacket);
                }
                // Update fluid packet's progress.
                fluidPacket.move(this.getTargetSpeed(), this.getAcceleration());
                // Delete fluid packet if it's been in the pipe for too long.
                if (fluidPacket.getAge() > ItemInPipe.DESPAWN_AGE) {
                    iterator.remove();
                    sendBlockUpdate = true;
                    continue;
                }
                // Handle fluid packets that have reached the end of the pipe.
                if (fluidPacket.getProgress() >= ItemInPipe.PIPE_LENGTH) {
                    boolean remove = false;
                    // Get the container to place the item in.
                    BlockPos containerPos = pos.relative(fluidPacket.getTargetDirection());
                    BlockEntity blockEntity = level.getBlockEntity(containerPos);
                    // Check if it's a pipe.
                    if (blockEntity instanceof FluidPipeEntity nextPipe) {
                        // Check that the fluid in the next pipe matches the fluid in this pipe.
                        if (nextPipe.emptyOrMatches(this.fluid)) {
                            nextPipe.setFluid(this.fluid);
                            remove = true;
                            // Check the remaining capacity of the next pipe.
                            int amountToPass = Math.min(fluidPacket.getAmount(), nextPipe.remainingCapacity());
                            if (amountToPass == fluidPacket.getAmount()) {
                                // If there is enough space for the packet as-is, then insert it.
                                fluidPacket.resetProgress(fluidPacket.getTargetDirection().getOpposite());
                                nextPipe.insertFluidPacket(level, fluidPacket);
                            } else {
                                remove = false;
                                // If the packet is large enough to be split.
                                if (amountToPass >= FluidPipeEntity.MIN_PACKET_SIZE) {
                                    // Create a new packet with the amount to pass and insert it into the next pipe.
                                    FluidInPipe newPacket = fluidPacket.copyWithAmount(amountToPass);
                                    newPacket.resetProgress(fluidPacket.getTargetDirection().getOpposite());
                                    nextPipe.insertFluidPacket(level, newPacket);
                                    // Reduce the size of the current packet and leave it to bounce back into this pipe.
                                    fluidPacket.setAmount(fluidPacket.getAmount() - amountToPass);
                                }
                                // Otherwise do nothing and let the whole packet bounce back.
                            }
                            // Update the next pipe.
                            level.sendBlockUpdated(containerPos, nextPipe.getBlockState(), nextPipe.getBlockState(), 2);
                        }
                    } else if (blockEntity != null) {
                        // Attempt to insert into a container.
                        remove = Services.LOADER_SERVICE.handleFluidInsertion(this, level, pos, state, blockEntity, containerPos, this.fluid, fluidPacket);
                    }
                    if (remove) {
                        // Delete the packet.
                        iterator.remove();
                    } else {
                        // If the packet is not being removed, bounce it back into this pipe and reroute it.
                        fluidPacket.resetProgress(fluidPacket.getTargetDirection());
                        this.routePacket(state, fluidPacket);
                    }
                    sendBlockUpdate = true;
                }
            }
            // Add any queued packets created by bounce back routing etc.
            this.addQueuedPackets(level, false);
        }
        // Update if anything changed that the client needs to know about.
        if (sendBlockUpdate) {
            level.sendBlockUpdated(pos, state, state, 2);
        }
    }

    @Override
    public void tickClient(Level level, BlockPos pos) {
        // Update last render width.
        this.lastRenderWidth = this.targetRenderWidth;
        // Skip this tick if nothing is going on.
        if (!this.contents.isEmpty()) {
            ListIterator<FluidInPipe> iterator = this.contents.listIterator();
            // Hold the total amount of fluid in the pipe.
            int totalAmount = 0;
            // By default, no side cuboids rendered.
            Arrays.fill(this.skipRenderingSide, true);
            while (iterator.hasNext()) {
                FluidInPipe fluidPacket = iterator.next();
                totalAmount += fluidPacket.getAmount();
                // The directions that the packet is going to and coming from should have a rendered fluid cuboid.
                this.skipRenderingSide[fluidPacket.getTargetDirection().get3DDataValue()] = false;
                this.skipRenderingSide[fluidPacket.getFromDirection().get3DDataValue()] = false;
                // Skip the rest of the tick if the packet was added during this game tick; prevents double-ticking of a packet moving between two pipes.
                if (this.tickAdded.containsKey(fluidPacket)) {
                    if (this.tickAdded.get(fluidPacket) == level.getGameTime()) {
                        continue;
                    }
                    this.tickAdded.remove(fluidPacket);
                }
                // Move the fluid packet.
                fluidPacket.move(this.getTargetSpeed(), this.getAcceleration());
                // Handle fluid packets that have reached the end of the pipe.
                if (fluidPacket.getProgress() >= ItemInPipe.PIPE_LENGTH) {
                    // Handling is simplified on the client-side. Any updates will be sent in by the server and the rendering will smooth out any jumps.
                    BlockPos nextPos = pos.relative(fluidPacket.getTargetDirection());
                    if (level.getBlockEntity(nextPos) instanceof FluidPipeEntity nextPipe && nextPipe.emptyOrMatches(this.fluid)) {
                        fluidPacket.resetProgress(fluidPacket.getTargetDirection().getOpposite());
                        nextPipe.setFluid(this.fluid);
                        nextPipe.insertFluidPacket(level, fluidPacket);
                        iterator.remove();
                    }
                }
            }
            // Calculate new target render width based on the amount of fluid in the pipe. Minimum one pixel, maximum seven pixels.
            this.targetRenderWidth = Math.min(1.0F, (float) Math.sqrt(totalAmount) / (float) Math.sqrt(FluidPipeEntity.CAPACITY)) * (7.0F / 16.0F);
        } else {
            // Even if the pipe is empty there should still be a slow transition to zero target render width instead of disappearing instantaneously.
            this.targetRenderWidth = 0.0F;
        }
        // Limit the change in render width, so it transitions smoothly over several ticks.
        this.targetRenderWidth = Math.clamp(this.targetRenderWidth, this.lastRenderWidth - MAX_RENDER_WIDTH_CHANGE, this.lastRenderWidth + MAX_RENDER_WIDTH_CHANGE);
    }

    @Override
    protected void update(ServerLevel level, BlockState state, BlockPos pos, Direction direction, boolean wasConnected) {
        if (!this.contents.isEmpty()) {
            // Use an iterator so packets can be deleted on the fly.
            ListIterator<FluidInPipe> iterator = this.contents.listIterator();
            while (iterator.hasNext()) {
                FluidInPipe fluidPacket = iterator.next();
                if (!wasConnected || (fluidPacket.getTargetDirection() == direction && fluidPacket.getFromDirection() != direction && fluidPacket.getProgress() < ItemInPipe.HALFWAY)) {
                    // Reroute packets if the target direction is no longer available or if new directions are available.
                    this.routePacket(state, fluidPacket);
                } else if ((fluidPacket.getFromDirection() == direction && fluidPacket.getProgress() < ItemInPipe.HALFWAY) || (fluidPacket.getTargetDirection() == direction && fluidPacket.getProgress() >= ItemInPipe.HALFWAY)) {
                    // Delete packets if they were in a side of the pipe that no longer exists.
                    iterator.remove();
                }
            }
            // Add any additional packets created by routing.
            this.addQueuedPackets(level, false);
        }
        // Always flag a block update to be safe.
        this.setChanged();
        level.sendBlockUpdated(pos, state, state, 2);
    }

    @Override
    public int getComparatorOutput() {
        if (this.contents.isEmpty()) {
            return 0;
        }
        // If there is any fluid at all then the output should be at least 1.
        return Math.max(1, Math.round(15.0F * (float) this.totalAmount() / CAPACITY));
    }

    @Override
    public short getTargetSpeed() {
        FluidState fluidState = this.fluid.getFluid().defaultFluidState();
        // Thin fluids travel faster than thick fluids.
        if (fluidState.is(ClassicPipes.THIN_FLUIDS)) {
            return ItemInPipe.DEFAULT_SPEED * 4;
        } else if (fluidState.is(ClassicPipes.THICK_FLUIDS) && this.level != null && !this.level.environmentAttributes().getDimensionValue(EnvironmentAttributes.FAST_LAVA)) {
            return ItemInPipe.DEFAULT_SPEED;
        } else {
            return ItemInPipe.DEFAULT_SPEED * 2;
        }
    }

    @Override
    public short getAcceleration() {
        return ItemInPipe.DEFAULT_ACCELERATION;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.contents.clear();
        this.tickAdded.clear();
        super.loadAdditional(valueInput);
        ValueInput.TypedInputList<FluidInPipe> fluidPacketList = valueInput.listOrEmpty("fluid_packets", FluidInPipe.CODEC);
        fluidPacketList.forEach(this.contents::add);
        valueInput.read("fluid_data", FluidWithData.CODEC).ifPresent(this::setFluid);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        ValueOutput.TypedOutputList<FluidInPipe> fluidPacketList = valueOutput.list("fluid_packets", FluidInPipe.CODEC);
        for (FluidInPipe fluidPacket : this.contents) {
            if (fluidPacket.getAmount() > 0) {
                fluidPacketList.add(fluidPacket);
            }
        }
        valueOutput.store("fluid_data", FluidWithData.CODEC, this.fluid);
    }

    /**
     * Add packets from the queue to the contents. This must not be called while any iteration of contents could be happening.
     * @param level The current level.
     * @param waitForNextTick True if double ticks need to be handled for this packet.
     */
    public void addQueuedPackets(Level level, boolean waitForNextTick) {
        for (FluidInPipe fluidPacket : this.queued) {
            this.contents.add(fluidPacket);
            if (waitForNextTick) {
                this.tickAdded.put(fluidPacket, level.getGameTime());
            }
        }
        this.setChanged();
        this.queued.clear();
    }

    /**
     * @param fluid The fluid to check.
     * @return True if the given fluid is the same as the fluid in this pipe, or if this pipe is empty and can accept a new fluid.
     */
    public boolean emptyOrMatches(FluidWithData fluid) {
        return this.contents.isEmpty() || this.fluid.equals(fluid);
    }

    /**
     * @return The total amount of fluid stored in all fluid packets in this pipe.
     */
    public int totalAmount() {
        int total = 0;
        for (FluidInPipe fluidPacket : this.contents) {
            total += fluidPacket.getAmount();
        }
        return total;
    }

    /**
     * @return The amount of fluid that can still be added to this pipe.
     */
    public int remainingCapacity() {
        return CAPACITY - this.totalAmount();
    }

    public void setFluid(FluidWithData fluid) {
        this.fluid = fluid;
    }

    /**
     * Insert a fluid packet into this pipe and handle its routing.
     * @param level The current level.
     * @param fluidPacket The packet to insert.
     */
    public void insertFluidPacket(Level level, FluidInPipe fluidPacket) {
        this.queued.add(fluidPacket);
        this.routePacket(fluidPacket);
        // Insert the fluid packet and any additional packets created by routing.
        this.addQueuedPackets(level, true);
    }

    /**
     * @param state The current block state.
     * @param fluidPacket The fluid packet being routed.
     * @return The directions that this fluid packet can be sent.
     */
    protected List<Direction> getValidDirections(BlockState state, FluidInPipe fluidPacket) {
        List<Direction> validDirections = new ArrayList<>();
        Direction direction = MiscUtil.nextDirection(fluidPacket.getFromDirection());
        for (int i = 0; i < 5; i++) {
            if (this.isPipeConnected(state, direction)) {
                validDirections.add(direction);
            }
            direction = MiscUtil.nextDirection(direction);
        }
        return validDirections;
    }

    /**
     * Update the target direction of a fluid packet travelling through this pipe, splitting it into multiple packets if necessary.
     * After using this method, always call {@code addQueuedPackets} once you have finished iterating over the pipe contents.
     * @param state The current block state.
     * @param fluidPacket The packet to be routed.
     */
    public void routePacket(BlockState state, FluidInPipe fluidPacket) {
        // Get valid directions.
        List<Direction> validDirections = this.getValidDirections(state, fluidPacket);
        int numDirections = validDirections.size();
        if (numDirections == 0) {
            // Bounce the packet back the way it came.
            fluidPacket.setTargetDirection(fluidPacket.getFromDirection());
        } else if (numDirections == 1) {
            // Only one option for where the packet can go.
            fluidPacket.setTargetDirection(validDirections.getFirst());
        } else {
            if (fluidPacket.getAmount() > MIN_PACKET_SIZE) {
                // Split the packet according to the number of valid directions.
                int splitAmount = fluidPacket.getAmount() / numDirections;
                // Store remainder of the division so fluid is not lost when split.
                int leftoverAmount = fluidPacket.getAmount() % numDirections;
                // Shuffle the directions randomly to determine which one gets the extra remainder.
                Collections.shuffle(validDirections);
                for (int i = 0; i < numDirections; i++) {
                    if (i == 0) {
                        // The current existing packet gets the extra remainder.
                        fluidPacket.setAmount(splitAmount + leftoverAmount);
                        fluidPacket.setTargetDirection(validDirections.get(i));
                    } else {
                        // New packets created for the other valid directions.
                        FluidInPipe newPacket = fluidPacket.copyWithAmount(splitAmount);
                        newPacket.setTargetDirection(validDirections.get(i));
                        this.queued.add(newPacket);
                    }
                }
            } else if (this.getLevel() != null) {
                // Route the packet randomly without splitting it if it's already at or below the minimum packet size.
                fluidPacket.setTargetDirection(validDirections.get(this.getLevel().getRandom().nextInt(validDirections.size())));
            }
        }
    }

    /**
     * Update the target direction of a fluid packet travelling through this pipe, splitting it into multiple packets if necessary.
     * After using this method, always call {@code addQueuedPackets} once you have finished iterating over the pipe contents.
     * @param fluidPacket The packet to be routed.
     */
    public void routePacket(FluidInPipe fluidPacket) {
        this.routePacket(this.getBlockState(), fluidPacket);
    }

    public FluidWithData getFluid() {
        return this.fluid;
    }

    /**
     * @return True if there are no fluid packets in this pipe.
     */
    public boolean isEmpty() {
        return this.contents.isEmpty();
    }

    public List<FluidInPipe> getContents() {
        return this.contents;
    }

}
