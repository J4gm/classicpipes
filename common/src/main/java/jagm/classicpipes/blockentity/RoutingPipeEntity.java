package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.NetworkedPipeBlock;
import jagm.classicpipes.inventory.container.Filter;
import jagm.classicpipes.inventory.container.FilterContainer;
import jagm.classicpipes.inventory.container.SingleItemFilterContainer;
import jagm.classicpipes.inventory.menu.RoutingPipeMenu;
import jagm.classicpipes.util.MiscUtil;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Networked pipe for routing items through a network. */
public class RoutingPipeEntity extends NetworkedPipeEntity implements MenuProvider, OverflowHandlingPipe {

    // Filter containing items that should be routed here.
    private final SingleItemFilterContainer filter;
    // True if this is a default route.
    private boolean defaultRoute;
    // Lists of items that cannot fit in adjacent containers, mapped to each direction.
    private final Map<Direction, List<ItemStack>> cannotFit;
    // Timer to re-check if the adjacent container is still full.
    private int overflowCheck;

    public RoutingPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.ROUTING_PIPE_ENTITY, pos, state);
        this.filter = new SingleItemFilterContainer(this, 9, false);
        this.defaultRoute = false;
        this.cannotFit = new HashMap<>();
        this.overflowCheck = 0;
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        super.tickServer(level, pos, state);
        // Clear the full container map every five seconds.
        if (this.overflowCheck++ > 100) {
            this.overflowCheck = 0;
            this.cannotFit.clear();
        }
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.filter.clearContent();
        super.loadAdditional(valueInput);
        ValueInput.TypedInputList<ItemStackWithSlot> filterList = valueInput.listOrEmpty("filter", ItemStackWithSlot.CODEC);
        for (ItemStackWithSlot slotStack : filterList) {
            this.filter.setItem(slotStack.slot(), slotStack.stack());
        }
        this.filter.setMatchComponents(valueInput.getBooleanOr("match_components", false));
        this.defaultRoute = valueInput.getBooleanOr("default_route", false);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        ValueOutput.TypedOutputList<ItemStackWithSlot> filterList = valueOutput.list("filter", ItemStackWithSlot.CODEC);
        for (int slot = 0; slot < this.filter.getContainerSize(); slot++) {
            ItemStack stack = this.filter.getItem(slot);
            if (!stack.isEmpty()) {
                filterList.add(new ItemStackWithSlot(slot, stack));
            }
        }
        valueOutput.putBoolean("match_components", this.filter.shouldMatchComponents());
        valueOutput.putBoolean("default_route", this.defaultRoute);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container." + ClassicPipes.MOD_ID + ".routing_pipe");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new RoutingPipeMenu(id, playerInventory, this.filter, this.defaultRoute);
    }

    public boolean shouldMatchComponents() {
        return this.filter.shouldMatchComponents();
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

    /**
     * @param stack The stack being checked against this pipe's filter.
     * @return True if the given item matches this pipe's filter.
     */
    public FilterContainer.MatchingResult canRouteItemHere(ItemStack stack) {
        return this.filter.matches(stack);
    }

    public Filter getFilter() {
        return this.filter;
    }

    @Override
    public void markCannotFit(ItemStack stack, Direction direction) {
        if (this.cannotFit.containsKey(direction)) {
            MiscUtil.mergeStackIntoList(this.cannotFit.get(direction), stack);
        } else {
            List<ItemStack> stacks = new ArrayList<>();
            stacks.add(stack);
            this.cannotFit.put(direction, stacks);
        }
    }

    @Override
    public boolean itemCanFit(ItemStack stack) {
        for (Direction direction : Direction.values()) {
            if (this.getBlockState().getValue(NetworkedPipeBlock.PROPERTY_BY_DIRECTION.get(direction)).equals(NetworkedPipeBlock.ConnectionState.UNLINKED)) {
                if (!this.cannotFit.containsKey(direction) || this.cannotFit.get(direction).stream().noneMatch(cannotFitStack -> ItemStack.isSameItemSameComponents(cannotFitStack, stack))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * @param stack The stack to check.
     * @param direction The direction of the adjacent container to check.
     * @return False if a stack has been marked as not fitting in an adjacent container, otherwise true.
     */
    public boolean itemCanFit(ItemStack stack, Direction direction) {
        if (this.getBlockState().getValue(NetworkedPipeBlock.PROPERTY_BY_DIRECTION.get(direction)).equals(NetworkedPipeBlock.ConnectionState.UNLINKED)) {
            return !this.cannotFit.containsKey(direction) || this.cannotFit.get(direction).stream().noneMatch(cannotFitStack -> ItemStack.isSameItemSameComponents(cannotFitStack, stack));
        }
        return false;
    }

}
