package jagm.classicpipes.blockentity;

import jagm.classicpipes.block.PipeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Base class for all pipe block entities. */
public abstract class PipeEntity extends BlockEntity {

    private final List<ScheduledPipeUpdate> updates;

    public PipeEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.updates = new ArrayList<>();
    }

    /**
     * Code to be executed every tick.
     * @param level The current level.
     * @param pos The position of this block.
     * @param state The block state of this block.
     * @param blockEntity The block entity being ticked.
     * @param <T> The type of the block entity.
     */
    public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T blockEntity) {
        if (blockEntity instanceof PipeEntity pipe) {
            if (level instanceof ServerLevel serverLevel) {
                // Server
                pipe.tickServer(serverLevel, pos, state);
                // Perform pipe updates after the tick to prevent concurrent modification of pipe contents.
                for (ScheduledPipeUpdate update : pipe.updates) {
                    pipe.update(update.level(), update.state(), update.pos(), update.direction(), update.wasConnected());
                }
                pipe.updates.clear();
            } else {
                // Client
                pipe.tickClient(level, pos);
            }
        }
    }

    /**
     * Code to be executed on the server every tick.
     * @param level The current level.
     * @param pos The position of this block.
     * @param state The block state of this block.
     */
    public abstract void tickServer(ServerLevel level, BlockPos pos, BlockState state);

    /**
     * Code to be executed on the client every tick.
     * @param level The current level.
     * @param pos The position of this block.
     */
    public abstract void tickClient(Level level, BlockPos pos);

    /**
     * Schedule a call to {@code update} at the end of the current tick.
     * @param level The current level.
     * @param state The block state of this block.
     * @param pos The position of this block.
     * @param direction The direction of the connection.
     * @param wasConnected True if the connection was severed, false if it was created.
     */
    public final void scheduleUpdate(ServerLevel level, BlockState state, BlockPos pos, Direction direction, boolean wasConnected) {
        this.updates.add(new ScheduledPipeUpdate(level, state, pos, direction, wasConnected));
    }

    /**
     * Update the pipe when a connection changes.
     * @param level The current level.
     * @param state The block state of this block.
     * @param pos The position of this block.
     * @param direction The direction of the connection.
     * @param wasConnected True if the connection was severed, false if it was created.
     */
    protected abstract void update(ServerLevel level, BlockState state, BlockPos pos, Direction direction, boolean wasConnected);

    /**
     * @return The redstone output strength of a comparator reading this pipe.
     */
    public abstract int getComparatorOutput();

    /**
     * @return The speed in pipe units per tick that items/packets will attempt to reach when travelling in this pipe. 2048 pipe units = 1 block.
     */
    public abstract short getTargetSpeed();

    /**
     * @return The acceleration imparted on items/packets travelling through this pipe each tick in pipe units per tick. 2048 pipe units = 1 block.
     */
    public abstract short getAcceleration();

    /**
     * @param state The block state of the pipe.
     * @param direction The direction being checked.
     * @return True if the pipe is connected to something in the given direction.
     */
    protected final boolean isPipeConnected(BlockState state, Direction direction) {
        if (state.getBlock() instanceof PipeBlock pipeBlock) {
            return pipeBlock.isPipeConnected(state, direction);
        }
        return false;
    }

    /**
     * @param state The block state of the pipe.
     * @return The number of directions in which this pipe is connected to something.
     */
    protected final int countConnections(BlockState state) {
        int count = 0;
        for (Direction direction : Direction.values()) {
            if (isPipeConnected(state, direction)) {
                count++;
            }
        }
        return count;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private record ScheduledPipeUpdate(ServerLevel level, BlockState state, BlockPos pos, Direction direction, boolean wasConnected) {
    }

}
