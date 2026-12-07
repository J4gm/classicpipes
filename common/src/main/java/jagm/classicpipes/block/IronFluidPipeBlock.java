package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.blockentity.IronFluidPipeEntity;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Fluid pipe that routes fluids in a single direction.
 * @see IronFluidPipeEntity
 */
public class IronFluidPipeBlock extends FluidPipeBlock {

    /** Property defining the direction to send fluids. */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    /** Property defining whether the pipe should send fluids in the opposite direction. */
    public static final BooleanProperty ENABLED = BlockStateProperties.ENABLED;

    public IronFluidPipeBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState()
                .setValue(FACING, Direction.DOWN)
                .setValue(ENABLED, false)
        );
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new IronFluidPipeEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.IRON_FLUID_PIPE_ENTITY ? IronFluidPipeEntity::tick : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, ENABLED);
    }

    // The direction that fluids should be routed when a redstone signal is applied.
    private Direction getSecondaryDirection(Direction primaryDirection, BlockState state) {
        // Return opposite direction if connected.
        if (this.isPipeConnected(state, primaryDirection.getOpposite())) {
            return primaryDirection.getOpposite();
        }
        // Otherwise a redstone signal should have no effect.
        return primaryDirection;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState superState = super.getStateForPlacement(context);
        if (superState != null) {
            // For each direction check if the pipe is connected to something.
            for (Direction direction : Direction.values()) {
                if (this.isPipeConnected(superState, direction)) {
                    // Set FACING to the first connected direction.
                    return superState.trySetValue(FACING, direction);
                }
            }
            return superState;
        }
        return this.defaultBlockState();
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pipePos, Direction initialDirection, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        BlockState superState = super.updateShape(state, level, scheduledTickAccess, pipePos, initialDirection, neighborPos, neighborState, random);
        // The first direction to check is the current one.
        Direction direction = superState.getValue(FACING);
        // For each direction.
        for (int i = 0; i < 6; i++) {
            // Check if the pipe is connected to something.
            if (this.isPipeConnected(superState, direction)) {
                // If a connection is found, set FACING to that direction.
                return superState.setValue(FACING, direction);
            }
            direction = MiscUtil.nextDirection(direction);
        }
        return superState;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        // Right-clicking changes the direction that this sends fluids.
        if (player.getAbilities().mayBuild && !MiscUtil.itemIsPipe(player.getMainHandItem())) {
            Direction direction = MiscUtil.nextDirection(state.getValue(FACING));
            // For each direction except the current one.
            for (int i = 0; i < 5; i++) {
                // Check for a connection.
                if (this.isPipeConnected(state, direction)) {
                    // Set the new value of FACING and place the new block state in the world.
                    level.setBlock(pos, state.setValue(FACING, direction), 3);
                    if (level instanceof ServerLevel serverLevel) {
                        // Play wrench sound.
                        serverLevel.playSound(null, pos, ClassicPipes.PIPE_ADJUST_SOUND, SoundSource.BLOCKS);
                    }
                    if (level.getBlockEntity(pos) instanceof FluidPipeEntity pipe) {
                        // Re-route all fluid packets affected by the change of direction.
                        for (FluidInPipe fluidPacket : pipe.getContents()) {
                            if (fluidPacket.getProgress() < ItemInPipe.HALFWAY) {
                                pipe.routePacket(state, fluidPacket);
                            }
                        }
                        // Add any new queued packets from the routing process.
                        pipe.addQueuedPackets(level, false);
                        pipe.setChanged();
                    }
                    return InteractionResult.SUCCESS;
                }
                direction = MiscUtil.nextDirection(direction);
            }
            // If no alternative direction is found, do nothing.
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        if (!oldState.is(state.getBlock())) {
            this.checkPoweredState(level, pos, state);
        }
    }

    private void checkPoweredState(Level level, BlockPos pos, BlockState state) {
        // Check if the block is powered by redstone and enable/disable it accordingly.
        if (state.getValue(ENABLED) && !level.hasNeighborSignal(pos)) {
            level.setBlock(pos, state.setValue(ENABLED, false).setValue(FACING, this.getSecondaryDirection(state.getValue(FACING), state)), 2);
        } else if (!state.getValue(ENABLED) && level.hasNeighborSignal(pos)) {
            level.setBlock(pos, state.setValue(ENABLED, true).setValue(FACING, this.getSecondaryDirection(state.getValue(FACING), state)), 2);
        }
        // Re-route fluid packets affected by the change of direction.
        if (level.getBlockEntity(pos) instanceof FluidPipeEntity pipe) {
            for (FluidInPipe fluidPacket : pipe.getContents()) {
                if (fluidPacket.getProgress() < ItemInPipe.HALFWAY) {
                    pipe.routePacket(state, fluidPacket);
                }
            }
            // Add any new queued packets from the routing process.
            pipe.addQueuedPackets(level, false);
            pipe.setChanged();
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean b) {
        this.checkPoweredState(level, pos, state);
    }

}
