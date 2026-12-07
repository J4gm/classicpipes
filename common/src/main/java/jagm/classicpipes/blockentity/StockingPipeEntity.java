package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.StockingPipeBlock;
import jagm.classicpipes.inventory.container.Filter;
import jagm.classicpipes.inventory.container.FilterContainer;
import jagm.classicpipes.inventory.menu.StockingPipeMenu;
import jagm.classicpipes.item.LabelItem;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FacingOrNone;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import jagm.classicpipes.util.RequestedItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ItemStackWithSlot;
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

/** Networked pipe for keeping an adjacent container stocked with items. */
public class StockingPipeEntity extends NetworkedPipeEntity implements MenuProvider {

    // Filter specifying items to keep stocked.
    private final FilterContainer filter;
    // True if this should actively request items from the network.
    private boolean activeStocking;
    // Cache of filter items not contained in the adjacent container.
    private final List<ItemStack> missingItemsCache;
    // False if the cache should be refreshed.
    private boolean cacheInitialised = false;

    public StockingPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.STOCKING_PIPE_ENTITY, pos, state);
        this.filter = new FilterContainer(this, 9, true);
        this.activeStocking = false;
        this.missingItemsCache = new ArrayList<>();
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        super.tickServer(level, pos, state);
        // Initialise the cache.
        if (!this.cacheInitialised && !state.getValue(StockingPipeBlock.FACING).equals(FacingOrNone.NONE)) {
            this.updateCache(level);
            this.cacheInitialised = true;
        }
    }

    /**
     * Update the cache of missing items and request missing items if active stocking is enabled.
     * @param level The current level.
     */
    public void updateCache(ServerLevel level) {
        this.missingItemsCache.clear();
        Direction facing = this.getBlockState().getValue(StockingPipeBlock.FACING).getDirection();
        if (facing != null) {
            // Construct a collated list of all the filter items.
            List<ItemStack> filterItems = new ArrayList<>();
            for (ItemStack stack : this.filter) {
                if (stack.isEmpty()) {
                    continue;
                }
                MiscUtil.mergeStackIntoList(filterItems, stack.copy());
            }
            BlockPos containerPos = this.getBlockPos().relative(facing);
            // Check for an adjacent container.
            if (!filterItems.isEmpty() && Services.LOADER_SERVICE.canAccessContainer(level, containerPos, facing.getOpposite())) {
                // Get all the items in the container.
                List<ItemStack> containerItems = Services.LOADER_SERVICE.getAllContainerItems(level, containerPos, facing.getOpposite());
                // For each item in the filter.
                for (ItemStack filterStack : filterItems) {
                    int amountFound = 0;
                    boolean isLabel = filterStack.getItem() instanceof LabelItem;
                    // Check if the item is already in the container.
                    for (ItemStack containerStack : containerItems) {
                        if (isLabel) {
                            // Check for label matches,
                            if (((LabelItem) filterStack.getItem()).itemMatches(filterStack, containerStack)) {
                                amountFound += containerStack.getCount();
                            }
                        } else if (this.shouldMatchComponents() ? ItemStack.isSameItemSameComponents(filterStack, containerStack) : ItemStack.isSameItem(filterStack, containerStack)) {
                            // Direct item match.
                            amountFound += containerStack.getCount();
                            // Break if match components is enabled because there won't be another matching item in that case.
                            if (this.shouldMatchComponents()) {
                                break;
                            }
                        }
                    }
                    // Add missing amount to the missing items cache.
                    if (amountFound < filterStack.getCount()) {
                        this.missingItemsCache.add(filterStack.copyWithCount(filterStack.getCount() - amountFound));
                    }
                }
                // Try requesting the network for missing items.
                if (this.activeStocking) {
                    this.tryRequests(level);
                }
            }
        }
    }

    /**
     * Mark the cache to be refreshed next tick.
     */
    public void updateCache() {
        this.cacheInitialised = false;
    }

    /**
     * Request missing items from the network.
     * @param level The current level.
     */
    public void tryRequests(ServerLevel level) {
        if (this.hasNetwork()) {
            for (ItemStack stack : this.missingItemsCache) {
                // Get the number of the item that have already been requested from the network.
                int alreadyRequested = this.getAlreadyRequested(stack);
                if (alreadyRequested < stack.getCount()) {
                    // Make a request for remaining missing items.
                    this.getNetwork().request(level, stack.copyWithCount(stack.getCount() - alreadyRequested), this.getBlockPos(), null, true, this.shouldMatchComponents());
                }
            }
        }
    }

    /**
     * @param stack The item to check.
     * @return The amount of the given item that has already been requested to this stocking pipe.
     */
    public int getAlreadyRequested(ItemStack stack) {
        boolean isLabel = stack.getItem() instanceof LabelItem;
        int alreadyRequested = 0;
        // Check how many of the item have already been delivered to this pipe but haven't made it to the container yet.
        for (ItemInPipe item : this.contents) {
            ItemStack pipeStack = item.getStack();
            if (ItemStack.isSameItemSameComponents(stack, pipeStack) || (!this.shouldMatchComponents() && ItemStack.isSameItem(stack, pipeStack)) || isLabel && ((LabelItem) stack.getItem()).itemMatches(stack, pipeStack)) {
                alreadyRequested += pipeStack.getCount();
            }
        }
        // Check how many of the item have already been requested from the network.
        for (RequestedItem requestedItem : this.getNetwork().getRequestedItems()) {
            if (requestedItem.getDestination().equals(this.getBlockPos()) && (requestedItem.matches(stack, this.shouldMatchComponents()) || isLabel && ((LabelItem) stack.getItem()).itemMatches(stack, requestedItem.getStack()))) {
                alreadyRequested += requestedItem.getAmountRemaining();
            }
        }
        return alreadyRequested;
    }

    public boolean isActiveStocking() {
        return this.activeStocking;
    }

    /**
     * Set whether this pipe should actively request items from the server, and if so then try the requests.
     * @param activeStocking True if active stocking should be enabled.
     */
    public void setActiveStocking(boolean activeStocking) {
        this.activeStocking = activeStocking;
        if (activeStocking && this.getLevel() instanceof ServerLevel serverLevel) {
            this.tryRequests(serverLevel);
        }
    }

    public boolean shouldMatchComponents() {
        return this.filter.shouldMatchComponents();
    }

    public List<ItemStack> getMissingItemsCache() {
        return this.missingItemsCache;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.filter.clearContent();
        super.loadAdditional(valueInput);
        ValueInput.TypedInputList<ItemStackWithSlot> filterList = valueInput.listOrEmpty("filter", MiscUtil.UNLIMITED_STACK_WITH_SLOT_CODEC);
        for (ItemStackWithSlot slotStack : filterList) {
            this.filter.setItem(slotStack.slot(), slotStack.stack());
        }
        this.filter.setMatchComponents(valueInput.getBooleanOr("match_components", true));
        this.activeStocking = valueInput.getBooleanOr("active_stocking", false);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        ValueOutput.TypedOutputList<ItemStackWithSlot> filterList = valueOutput.list("filter", MiscUtil.UNLIMITED_STACK_WITH_SLOT_CODEC);
        for (int slot = 0; slot < this.filter.getContainerSize(); slot++) {
            ItemStack stack = this.filter.getItem(slot);
            if (!stack.isEmpty()) {
                filterList.add(new ItemStackWithSlot(slot, stack));
            }
        }
        valueOutput.putBoolean("match_components", this.filter.shouldMatchComponents());
        valueOutput.putBoolean("active_stocking", this.activeStocking);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container." + ClassicPipes.MOD_ID + ".stocking_pipe");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new StockingPipeMenu(id, playerInventory, this.filter, this.activeStocking);
    }

    public Filter getFilter() {
        return this.filter;
    }

}
