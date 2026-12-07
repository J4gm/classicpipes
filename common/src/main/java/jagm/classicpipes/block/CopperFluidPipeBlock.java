package jagm.classicpipes.block;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.CopperFluidPipeEntity;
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
 * Fluid pipe for extracting fluids from containers.
 * @see CopperFluidPipeEntity
 */
public class CopperFluidPipeBlock extends FluidPipeBlock {

    /** Property holding the direction of the container that this pipe will extract from. */
    public static final EnumProperty<FacingOrNone> FACING = FacingOrNone.BLOCK_PROPERTY;
    /** Property that defines whether this pipe should currently be extracting. */
    public static final BooleanProperty ENABLED = BlockStateProperties.ENABLED;

    private final boolean inverted;

    public CopperFluidPipeBlock(Properties properties, boolean inverted) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState()
                .setValue(FACING, FacingOrNone.NONE)
                .setValue(ENABLED, false)
        );
        this.inverted = inverted;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CopperFluidPipeEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return blockEntityType == ClassicPipes.COPPER_FLUID_PIPE_ENTITY ? CopperFluidPipeEntity::tick : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, ENABLED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState superState = super.getStateForPlacement(context);
        if (superState != null) {
            // Search for a direction with an accessible container.
            for (Direction direction : Direction.values()) {
                if (this.isPipeConnected(superState, direction) && Services.LOADER_SERVICE.canAccessFluidContainer(context.getLevel(), context.getClickedPos().relative(direction), direction.getOpposite())) {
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
        BlockState superState = super.updateShape(state, level, scheduledTickAccess, pipePos, initialDirection, neighborPos, neighborState, random);
        // Select the first direction to check for the new FACING value, which should be the old FACING value, or DOWN if FACING was NONE.
        Direction direction = state.getValue(FACING) == FacingOrNone.NONE ? Direction.DOWN : state.getValue(FACING).getDirection();
        // For each direction.
        for (int i = 0; i < 6; i++) {
            // Check for an accessible container.
            if (this.isPipeConnected(superState, direction) && Services.LOADER_SERVICE.canAccessFluidContainer((Level) level, pipePos.relative(direction), direction.getOpposite())) {
                // Set FACING to the direction of the first container found.
                return superState.setValue(FACING, FacingOrNone.with(direction));
            }
            direction = MiscUtil.nextDirection(direction);
        }
        // If no container was found, set FACING to NONE.
        return superState.setValue(FACING, FacingOrNone.NONE);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pipePos, Player player, BlockHitResult hitResult) {
        // Right-clicking the pipe changes the FACING direction if there is more than one valid adjacent container.
        if (player.getAbilities().mayBuild && !MiscUtil.itemIsPipe(player.getMainHandItem()) && state.getValue(FACING) != FacingOrNone.NONE) {
            // The first direction to check is the next direction from the current one.
            Direction direction = MiscUtil.nextDirection(state.getValue(FACING).getDirection());
            // For each direction except the current one.
            for (int i = 0; i < 5; i++) {
                // Check for an accessible container.
                if (this.isPipeConnected(state, direction) && Services.LOADER_SERVICE.canAccessFluidContainer(level, pipePos.relative(direction), direction.getOpposite())) {
                    // If an accessible container is found, set the new block state in the world with the new FACING value.
                    level.setBlock(pipePos, state.setValue(FACING, FacingOrNone.with(direction)), 3);
                    if (level instanceof ServerLevel serverLevel) {
                        // Play wrench sound.
                        serverLevel.playSound(null, pipePos, ClassicPipes.PIPE_ADJUST_SOUND, SoundSource.BLOCKS);
                    }
                    return InteractionResult.SUCCESS;
                }
                direction = MiscUtil.nextDirection(direction);
            }
            // Do nothing if there were no other accessible containers.
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        if (!oldState.is(state.getBlock())) {
            this.checkPoweredState(level, pos, state);
        }
    }

    // Check if the block is powered by redstone and enable/disable it accordingly.
    private void checkPoweredState(Level level, BlockPos pos, BlockState state) {
        if (state.getValue(ENABLED) && level.hasNeighborSignal(pos) == this.inverted) {
            level.setBlock(pos, state.setValue(ENABLED, false), 2);
        } else if (!state.getValue(ENABLED) && level.hasNeighborSignal(pos) != this.inverted) {
            level.setBlock(pos, state.setValue(ENABLED, true), 2);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean b) {
        this.checkPoweredState(level, pos, state);
    }

    @Override
    protected boolean canConnectToPipe(PipeBlock pipeBlock){
        // Cannot connect to other copper fluid pipe blocks.
        return super.canConnectToPipe(pipeBlock) && !(pipeBlock instanceof CopperFluidPipeBlock);
    }

}
