package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.MatchingPipeBlock;
import jagm.classicpipes.inventory.menu.MatchingPipeMenu;
import jagm.classicpipes.item.LabelItem;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FacingOrNone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;

/** Networked pipe which filters items against the contents of an adjacent container. */
public class MatchingPipeEntity extends NetworkedPipeEntity implements MenuProvider, MatchingPipe {

    // True if the matching pipe should filter items according to exact components.
    private boolean matchComponents;
    // Cache of the items in the adjacent container.
    private final List<ItemStack> cache;
    // Flag indicating if the cache needs to be refreshed.
    private boolean cacheInitialised;
    // List of items that should not be routed here because the container is too full to fit them.
    private final List<ItemStack> cannotFit;

    public MatchingPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.MATCHING_PIPE_ENTITY, pos, state);
        this.matchComponents = false;
        this.cache = new ArrayList<>();
        this.cacheInitialised = false;
        this.cannotFit = new ArrayList<>();
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        // Check if the cache needs to be refreshed.
        if (!this.cacheInitialised && !state.getValue(MatchingPipeBlock.FACING).equals(FacingOrNone.NONE)) {
            this.updateCache(level, pos, state.getValue(MatchingPipeBlock.FACING).getDirection());
            this.cacheInitialised = true;
        }
        super.tickServer(level, pos, state);
    }

    // Refresh the cache.
    private void updateCache(ServerLevel level, BlockPos pos, Direction facing) {
        this.cache.clear();
        this.cannotFit.clear();
        this.cache.addAll(Services.LOADER_SERVICE.getAllContainerItems(level, pos.relative(facing), facing.getOpposite()));
    }

    @Override
    public void updateCache() {
        this.cacheInitialised = false;
    }

    @Override
    public boolean matches(ItemStack stack) {
        if (this.itemCanFit(stack)) {
            for (ItemStack containerStack : this.cache) {
                if (containerStack.getItem() instanceof LabelItem labelItem && labelItem.itemMatches(containerStack, stack) || stack.is(containerStack.getItem()) && (!this.shouldMatchComponents() || ItemStack.isSameItemSameComponents(stack, containerStack))) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean itemCanFit(ItemStack stack) {
        for (ItemStack cannotFitStack : this.cannotFit) {
            if (ItemStack.isSameItemSameComponents(cannotFitStack, stack)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public NetworkedPipeEntity getAsPipe() {
        return this;
    }

    @Override
    public void markCannotFit(ItemStack stack, Direction direction) {
        this.cannotFit.add(stack);
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.cacheInitialised = false;
        super.loadAdditional(valueInput);
        this.matchComponents = valueInput.getBooleanOr("match_components", false);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        valueOutput.putBoolean("match_components", this.shouldMatchComponents());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container." + ClassicPipes.MOD_ID + ".matching_pipe");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new MatchingPipeMenu(id, playerInventory, this.shouldMatchComponents(), this);
    }

    public boolean shouldMatchComponents() {
        return this.matchComponents;
    }

    public void setMatchComponents(boolean matchComponents) {
        this.matchComponents = matchComponents;
    }

}
