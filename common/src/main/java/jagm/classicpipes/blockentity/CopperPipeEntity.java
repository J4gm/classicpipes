package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.CopperPipeBlock;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FacingOrNone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.function.Predicate;

/** Item pipe for extracting items from containers. */
public class CopperPipeEntity extends RoundRobinPipeEntity {

    private static final byte DEFAULT_COOLDOWN = 8;

    private byte cooldown;

    public CopperPipeEntity(BlockPos pos, BlockState state) {
        this(ClassicPipes.COPPER_PIPE_ENTITY, pos, state);
    }

    public CopperPipeEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState state) {
        super(blockEntityType, pos, state);
        this.cooldown = DEFAULT_COOLDOWN;
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        super.tickServer(level, pos, state);
        // If enabled and facing a container.
        if (state.getValue(CopperPipeBlock.ENABLED) && state.getValue(CopperPipeBlock.FACING) != FacingOrNone.NONE) {
            // If cooldown is finished.
            if (this.cooldown-- <= 0) {
                // Attempt item extraction.
                Direction direction = state.getValue(CopperPipeBlock.FACING).getDirection();
                if (Services.LOADER_SERVICE.handleItemExtraction(this, state, level, pos.relative(direction), direction.getOpposite(), this.extractAmount(), this.filterPredicate())) {
                    level.sendBlockUpdated(pos, state, state, 2);
                    this.setChanged();
                }
                // Reset cooldown.
                this.cooldown = DEFAULT_COOLDOWN;
            }
        }
    }

    /**
     * @return Maximum number of items to extract each time the cooldown finishes.
     */
    protected int extractAmount() {
        return 1;
    }

    /**
     * @return Predicate to test if the pipe can extract a certain item.
     */
    protected Predicate<ItemStack> filterPredicate() {
        return _ -> true;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        super.loadAdditional(valueInput);
        this.cooldown = valueInput.getByteOr("cooldown", DEFAULT_COOLDOWN);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        valueOutput.putByte("cooldown", this.cooldown);
    }

}
