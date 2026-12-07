package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.MatchingPipeBlock;
import jagm.classicpipes.block.ProviderPipeBlock;
import jagm.classicpipes.inventory.menu.StoragePipeMenu;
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
import java.util.Iterator;
import java.util.List;

/** Networked pipe combining the functions of a matching pipe and a provider pipe. */
public class StoragePipeEntity extends NetworkedPipeEntity implements MenuProvider, ProviderPipe, MatchingPipe {

    // True if this is a default route.
    private boolean defaultRoute;
    // True if this should only match items with the same components as those in the container.
    private boolean matchComponents;
    // True if this should leave one of each item type in the container.
    private boolean leaveOne;
    // Cache of items to provide to the network.
    private final List<ItemStack> providerCache;
    // Cache of items to match against.
    private final List<ItemStack> matchingCache;
    // False if the caches should be refreshed.
    private boolean cacheInitialised;
    // List of items that cannot fit in the container because it is full.
    private final List<ItemStack> cannotFit;

    public StoragePipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.STORAGE_PIPE_ENTITY, pos, state);
        this.defaultRoute = false;
        this.matchComponents = false;
        this.leaveOne = false;
        this.providerCache = new ArrayList<>();
        this.matchingCache = new ArrayList<>();
        this.cacheInitialised = false;
        this.cannotFit = new ArrayList<>();
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        // Initialise the caches.
        if (!this.cacheInitialised && !state.getValue(MatchingPipeBlock.FACING).equals(FacingOrNone.NONE)) {
            this.updateCache(level, pos, state.getValue(MatchingPipeBlock.FACING).getDirection());
            this.cacheInitialised = true;
        }
        super.tickServer(level, pos, state);
    }

    // Update the two caches.
    private void updateCache(ServerLevel level, BlockPos pos, Direction facing) {
        this.providerCache.clear();
        this.matchingCache.clear();
        this.cannotFit.clear();
        // Get extractable items from the container.
        List<ItemStack> extractableStacks = Services.LOADER_SERVICE.getExtractableContainerItems(level, pos.relative(facing), facing.getOpposite());
        Iterator<ItemStack> iterator = extractableStacks.iterator();
        while (iterator.hasNext()) {
            ItemStack stack = iterator.next();
            if (stack.getItem() instanceof LabelItem) {
                // Ignore labels.
                iterator.remove();
            } else if (this.shouldLeaveOne()) {
                // Shrink each stack if leave one is enabled.
                stack.shrink(1);
                if (stack.isEmpty()) {
                    iterator.remove();
                }
            }
        }
        this.providerCache.addAll(extractableStacks);
        // The matching cache should ignore leave one and include labels.
        this.matchingCache.addAll(Services.LOADER_SERVICE.getAllContainerItems(level, pos.relative(facing), facing.getOpposite()));
        // Inform the network that the cache has updated.
        if (this.hasNetwork()) {
            this.getNetwork().cacheUpdated();
        }
    }

    @Override
    public void updateCache() {
        this.cacheInitialised = false;
    }

    @Override
    public Direction getFacing() {
        return this.getBlockState().getValue(ProviderPipeBlock.FACING).getDirection();
    }

    @Override
    public boolean matches(ItemStack stack) {
        if (this.itemCanFit(stack)) {
            for (ItemStack containerStack : this.matchingCache) {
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
    public boolean isDefaultRoute() {
        return this.defaultRoute;
    }

    /**
     * Set whether this is a default route and update the network accordingly.
     * @param defaultRoute True if this should be a default route.
     */
    public void setDefaultRoute(boolean defaultRoute) {
        this.defaultRoute = defaultRoute;
        if (defaultRoute) {
            this.getNetwork().addPipe(this);
        } else {
            this.getNetwork().getDefaultRoutes().remove(this);
        }
    }

    public boolean shouldMatchComponents() {
        return this.matchComponents;
    }

    public void setMatchComponents(boolean matchComponents) {
        this.matchComponents = matchComponents;
    }

    /**
     * Set whether this should leave one of each item type, and update the caches accordingly.
     * @param leaveOne True if this should leave one of each item type in the container.
     */
    public void setLeaveOne(boolean leaveOne) {
        this.leaveOne = leaveOne;
        Direction facing = this.getBlockState().getValue(ProviderPipeBlock.FACING).getDirection();
        if (this.getLevel() instanceof ServerLevel && facing != null) {
            this.updateCache();
        }
    }

    public boolean shouldLeaveOne() {
        return this.leaveOne;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.cacheInitialised = false;
        super.loadAdditional(valueInput);
        this.defaultRoute = valueInput.getBooleanOr("default_route", false);
        this.matchComponents = valueInput.getBooleanOr("match_components", false);
        this.leaveOne = valueInput.getBooleanOr("leave_one", false);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        valueOutput.putBoolean("default_route", this.isDefaultRoute());
        valueOutput.putBoolean("match_components", this.shouldMatchComponents());
        valueOutput.putBoolean("leave_one", this.shouldLeaveOne());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container." + ClassicPipes.MOD_ID + ".storage_pipe");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new StoragePipeMenu(id, inventory, this.isDefaultRoute(), this.shouldMatchComponents(), this.shouldLeaveOne(), this);
    }

    @Override
    public List<ItemStack> getCache() {
        return this.providerCache;
    }

    @Override
    public boolean extractItem(ServerLevel level, ItemStack stack) {
        Direction facing = this.getBlockState().getValue(ProviderPipeBlock.FACING).getDirection();
        if (facing != null) {
            boolean extracted = Services.LOADER_SERVICE.extractSpecificItem(this, level, this.getBlockPos().relative(facing), facing.getOpposite(), stack.copy());
            this.updateCache();
            return extracted;
        }
        return false;
    }

    @Override
    public BlockPos getProviderPipePos() {
        return this.getBlockPos();
    }
}
