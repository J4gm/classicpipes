package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.PipeEntity;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FacingOrNone;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/** Networked pipe block that updates when an adjacent container changes in some way. */
public abstract class ContainerAdjacentNetworkedPipeBlock extends NetworkedPipeBlock {

    /** Property containing the direction that the pipe is facing, which should be the direction of an adjacent container. */
    public static final EnumProperty<FacingOrNone> FACING = FacingOrNone.BLOCK_PROPERTY;

    public ContainerAdjacentNetworkedPipeBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState().setValue(FACING, FacingOrNone.NONE));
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
            // Search for a direction with an accessible container.
            for (Direction direction : Direction.values()) {
                if (this.isPipeConnected(superState, direction) && Services.LOADER_SERVICE.canAccessContainer(context.getLevel(), context.getClickedPos().relative(direction), direction.getOpposite())) {
                    // Set FACING to the direction of the first container found.
                    return superState.trySetValue(FACING, FacingOrNone.with(direction));
                }
            }
            // If no container was found, set FACING to NONE.
            return superState.trySetValue(FACING, FacingOrNone.NONE);
        }
        return this.defaultBlockState();
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pipePos, Direction initialDirection, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        // Schedule fluid update if the block is waterlogged.
        if (state.getValue(WATERLOGGED)) {
            scheduledTickAccess.scheduleTick(pipePos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        // Get the current and future state of the connection in the given direction.
        boolean wasConnected = this.isPipeConnected(state, initialDirection);
        boolean willConnect = this.canConnect((Level) level, pipePos, initialDirection);
        // Set the new state.
        state = this.setPipeConnected(state, initialDirection, willConnect);
        // Select the first direction to check for the new FACING value, which should be the old FACING value, or DOWN if FACING was NONE.
        Direction direction = state.getValue(FACING) == FacingOrNone.NONE ? Direction.DOWN : state.getValue(FACING).getDirection();
        // Clear the FACING value.
        state = state.setValue(FACING, FacingOrNone.NONE);
        // For each direction.
        for (int i = 0; i < 6; i++) {
            // Check for an accessible container.
            if (this.isPipeConnected(state, direction) && Services.LOADER_SERVICE.canAccessContainer((Level) level, pipePos.relative(direction), direction.getOpposite())) {
                // Set FACING to the direction of the first container found.
                state = state.setValue(FACING, FacingOrNone.with(direction));
                break;
            }
            direction = MiscUtil.nextDirection(direction);
        }
        // Schedule a pipe update if the connection state changed.
        if (wasConnected != willConnect && level.getBlockEntity(pipePos) instanceof PipeEntity pipe && level instanceof ServerLevel serverLevel) {
            pipe.scheduleUpdate(serverLevel, state, pipePos, initialDirection, wasConnected);
        }
        return state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        Direction facing = state.getValue(FACING).getDirection();
        // Crouch-clicking the pipe changes the FACING direction if there is more than one valid adjacent container.
        if (player.getAbilities().mayBuild && player.isCrouching() && !MiscUtil.itemIsPipe(player.getMainHandItem()) && facing != null) {
            // The first direction to check is the next direction from the current one.
            Direction direction = MiscUtil.nextDirection(facing);
            // For each direction except the current one.
            for (int i = 0; i < 5; i++) {
                BlockPos nextPos = pos.relative(direction);
                // Check for an accessible container.
                if (this.isPipeConnected(state, direction) && Services.LOADER_SERVICE.canAccessContainer(level, nextPos, direction.getOpposite())) {
                    // If an accessible container is found, set the new block state in the world with the new FACING value.
                    BlockState newState = state.setValue(FACING, FacingOrNone.with(direction));
                    level.setBlock(pos, newState, 3);
                    if (level instanceof ServerLevel serverLevel) {
                        // Play wrench sound.
                        serverLevel.playSound(null, pos, ClassicPipes.PIPE_ADJUST_SOUND, SoundSource.BLOCKS);
                        // Run any code that should be run when the adjacent block updates.
                        this.onNeighborChange(newState, serverLevel, pos, nextPos);
                    }
                    return InteractionResult.SUCCESS;
                }
                direction = MiscUtil.nextDirection(direction);
            }
            // Do nothing if there were no other accessible containers.
        }
        return InteractionResult.PASS;
    }

    /**
     * Code to be run when an adjacent block updates, including when the contents of an adjacent container are updated.
     * When loaded by Forge or NeoForge, this method overrides the onNeighborChange method from IForgeBlock or IBlockExtension respectively.
     * When loaded by Fabric, this method is called from ContainerAdjacentPipeUpdaterMixin.
     * @param state The current block state of this block.
     * @param level The current level.
     * @param pos The position of this block.
     * @param neighbor The position of the adjacent block that updated.
     */
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {}

}
