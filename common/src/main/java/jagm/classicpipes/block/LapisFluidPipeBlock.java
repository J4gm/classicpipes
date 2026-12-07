package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.blockentity.LapisFluidPipeEntity;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FacingOrNone;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Fluid pipe that routes fluids into containers if possible.
 * @see LapisFluidPipeEntity
 */
public class LapisFluidPipeBlock extends FluidPipeBlock {

    /** Property defining the direction to an adjacent container. */
    public static final EnumProperty<FacingOrNone> FACING = FacingOrNone.BLOCK_PROPERTY;

    public LapisFluidPipeBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState().setValue(FACING, FacingOrNone.NONE));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LapisFluidPipeEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.LAPIS_FLUID_PIPE_ENTITY ? LapisFluidPipeEntity::tick : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState superState = super.getStateForPlacement(context);
        if (superState != null) {
            // For each direction check if the pipe is connected to a container.
            for (Direction direction : Direction.values()) {
                if (this.isPipeConnected(superState, direction) && Services.LOADER_SERVICE.canAccessFluidContainer(context.getLevel(), context.getClickedPos().relative(direction), direction.getOpposite())) {
                    // Set FACING to the first connected direction.
                    return superState.trySetValue(FACING, FacingOrNone.with(direction));
                }
            }
            return superState.trySetValue(FACING, FacingOrNone.NONE);
        }
        return this.defaultBlockState();
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pipePos, Direction initialDirection, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        BlockState superState = super.updateShape(state, level, scheduledTickAccess, pipePos, initialDirection, neighborPos, neighborState, random);
        // The first direction to check is the current one.
        Direction direction = superState.getValue(FACING) == FacingOrNone.NONE ? Direction.DOWN : superState.getValue(FACING).getDirection();
        // For each direction.
        for (int i = 0; i < 6; i++) {
            // Check if the pipe is connected to something.
            if (this.isPipeConnected(superState, direction) && Services.LOADER_SERVICE.canAccessFluidContainer((Level) level, pipePos.relative(direction), direction.getOpposite())) {
                // If a connection is found, set FACING to that direction.
                return superState.setValue(FACING, FacingOrNone.with(direction));
            }
            direction = MiscUtil.nextDirection(direction);
        }
        // If the pipe is not connected to any containers, set FACING to NONE.
        return superState.setValue(FACING, FacingOrNone.NONE);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pipePos, Player player, BlockHitResult hitResult) {
        // Right-clicking changes the pipe to face a different adjacent container.
        if (player.getAbilities().mayBuild && !MiscUtil.itemIsPipe(player.getMainHandItem()) && state.getValue(FACING) != FacingOrNone.NONE) {
            Direction direction = MiscUtil.nextDirection(state.getValue(FACING).getDirection());
            // For each direction except the current one.
            for (int i = 0; i < 5; i++) {
                // Check for an accessible container.
                if (this.isPipeConnected(state, direction) && Services.LOADER_SERVICE.canAccessFluidContainer(level, pipePos.relative(direction), direction.getOpposite())) {
                    // Set the new value of FACING and place the new block state in the world.
                    level.setBlock(pipePos, state.setValue(FACING, FacingOrNone.with(direction)), 3);
                    if (level instanceof ServerLevel serverLevel) {
                        // Play wrench sound.
                        serverLevel.playSound(null, pipePos, ClassicPipes.PIPE_ADJUST_SOUND, SoundSource.BLOCKS);
                    }
                    if (level.getBlockEntity(pipePos) instanceof FluidPipeEntity pipe) {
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

}
