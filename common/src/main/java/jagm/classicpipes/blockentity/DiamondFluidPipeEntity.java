package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.inventory.container.DirectionalFilterContainer;
import jagm.classicpipes.inventory.menu.DiamondFluidPipeMenu;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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

/** Fluid pipe for sorting fluids. */
public class DiamondFluidPipeEntity extends FluidPipeEntity implements MenuProvider {

    private final DirectionalFilterContainer filter;

    public DiamondFluidPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.DIAMOND_FLUID_PIPE_ENTITY, pos, state);
        // Fluid filters should always match components.
        this.filter = new DirectionalFilterContainer(this, true);
    }

    @Override
    protected List<Direction> getValidDirections(BlockState state, FluidInPipe fluidPacket) {
        List<Direction> validDirections = new ArrayList<>();
        // For each direction except the one the fluid packet came from, check if the direction has a matching filter.
        Direction direction = MiscUtil.nextDirection(fluidPacket.getFromDirection());
        ItemStack bucket = this.getFluid().getBucketStack();
        for (int i = 0; i < 5; i++) {
            if (this.isPipeConnected(state, direction) && filter.directionMatches(bucket, direction).matches) {
                validDirections.add(direction);
            }
            direction = MiscUtil.nextDirection(direction);
        }
        // Allow the fluid packet to go back the way it came if that direction has a matching filter.
        if (validDirections.isEmpty() && filter.directionMatches(bucket, direction).matches) {
            validDirections.add(fluidPacket.getFromDirection());
        }
        // For each direction except the one the fluid packet came from, check if any direction has an empty filter.
        if (validDirections.isEmpty()) {
            direction = MiscUtil.nextDirection(fluidPacket.getFromDirection());
            for (int i = 0; i < 5; i++) {
                if (this.isPipeConnected(state, direction) && filter.directionEmpty(direction)) {
                    validDirections.add(direction);
                }
                direction = MiscUtil.nextDirection(direction);
            }
        }
        // Allow the fluid packet to go back the way it came if the filter in that direction is empty.
        if (validDirections.isEmpty() && filter.directionEmpty(fluidPacket.getFromDirection())) {
            validDirections.add(fluidPacket.getFromDirection());
        }
        return validDirections;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.filter.clearContent();
        super.loadAdditional(valueInput);
        ValueInput.TypedInputList<ItemStackWithSlot> filterList = valueInput.listOrEmpty("filter", ItemStackWithSlot.CODEC);
        for (ItemStackWithSlot slotStack : filterList) {
            this.filter.setItem(slotStack.slot(), slotStack.stack());
        }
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
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container." + ClassicPipes.MOD_ID + ".diamond_fluid_pipe");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new DiamondFluidPipeMenu(id, playerInventory, this.filter);
    }

}
