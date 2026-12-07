package jagm.classicpipes.inventory.menu;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.RecipePipeEntity;
import jagm.classicpipes.inventory.container.FilterContainer;
import jagm.classicpipes.item.LabelItem;
import jagm.classicpipes.network.ClientBoundRecipePipePayload;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Menu for the recipe pipe. */
public class RecipePipeMenu extends FilterMenu {

    private final Direction[] ioDirections;
    private final List<Direction> availableDirections;
    private final BlockPos pos;
    private boolean blockingMode;

    // Client.
    public RecipePipeMenu(int id, Inventory playerInventory, ClientBoundRecipePipePayload payload) {
        this(id, playerInventory, new FilterContainer(null, 10, true), payload.slotDirections(), payload.availableDirections(), payload.pos(), payload.blockingMode());
        payload.items().forEach(stackWithSlot -> this.getFilter().setItem(stackWithSlot.slot(), stackWithSlot.stack()));
    }

    // Common.
    public RecipePipeMenu(int id, Inventory playerInventory, FilterContainer filter, Direction[] ioDirections, List<Direction> availableDirections, BlockPos pos, boolean blockingMode) {
        super(ClassicPipes.RECIPE_PIPE_MENU, id, filter);
        this.ioDirections = ioDirections;
        this.availableDirections = availableDirections;
        this.pos = pos;
        this.blockingMode = blockingMode;
        // Crafting grid.
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                this.addSlot(new FilterSlot(filter, j + i * 3, 53 + j * 18, 17 + i * 18));
            }
        }
        // Result slot.
        this.addSlot(new FilterSlot(filter, 9, 125, 35));
        this.addStandardInventorySlots(playerInventory, 8, 107);
    }

    public void setSlotDirection(int slot, Direction direction) {
        this.ioDirections[slot] = direction;
    }

    public Direction getSlotDirection(int slot) {
        return this.ioDirections[slot];
    }

    public BlockPos getPos() {
        return this.pos;
    }

    public boolean slotHasItem(int slot) {
        return this.getSlot(slot).hasItem();
    }

    /**
     * @param direction The current direction.
     * @return The next available direction.
     */
    public Direction nextDirection(Direction direction) {
        if (hasAvailableDirections()) {
            for (int i = 0; i < 6; i++) {
                direction = MiscUtil.nextDirection(direction);
                if (this.availableDirections.contains(direction)) {
                    return direction;
                }
            }
        }
        return direction;
    }

    /**
     * @param direction The current direction.
     * @return The previous available direction.
     */
    public Direction prevDirection(Direction direction) {
        if (hasAvailableDirections()) {
            for (int i = 0; i < 6; i++) {
                direction = MiscUtil.prevDirection(direction);
                if (this.availableDirections.contains(direction)) {
                    return direction;
                }
            }
        }
        return direction;
    }

    public boolean hasAvailableDirections() {
        return !this.availableDirections.isEmpty();
    }

    @Override
    public void clicked(int index, int button, ContainerInput containerInput, Player player) {
        if (index >= this.getFilter().getContainerSize() || index < 0 || containerInput.equals(ContainerInput.CLONE)) {
            // Handle a click normally if it's anywhere outside the filter or if the player is cloning the item in creative mode.
            super.clicked(index, button, containerInput, player);
        } else {
            Slot slot = this.slots.get(index);
            ItemStack stack = slot.getItem();
            if (containerInput == ContainerInput.QUICK_MOVE) {
                // Remove a filter item if it is shift-clicked.
                slot.set(ItemStack.EMPTY);
            } else if (containerInput == ContainerInput.PICKUP && (index != 9 || !(this.getCarried().getItem() instanceof LabelItem))) {
                if (stack.isEmpty()) {
                    // If the slot is empty, copy the cursor's carried stack into the slot. Place a single item on right-click, or the whole stack on left click.
                    slot.set(this.getCarried().copyWithCount(button == 0 ? this.getCarried().getCount() : 1));
                } else {
                    if (this.getCarried().isEmpty()) {
                        // If the slot is not empty and the cursor is not carrying an item, increment on right click and decrement on left click.
                        stack.grow(button == 0 ? -1 : 1);
                        if (stack.isEmpty()) {
                            slot.set(ItemStack.EMPTY);
                        }
                    } else if (ItemStack.isSameItemSameComponents(stack, this.getCarried())) {
                        // If the slot is not empty, but it's the same as the cursor's carried stack, increment.
                        stack.grow(1);
                    } else {
                        // TODO should this also have the option to place the whole stack?
                        slot.set(this.getCarried().copyWithCount(1));
                    }
                    if (stack.getCount() > 999) {
                        stack.setCount(999);
                    }
                }
            }
            slot.setChanged();
        }
    }

    public boolean isBlockingMode() {
        return this.blockingMode;
    }

    public void setBlockingMode(boolean blockingMode) {
        this.blockingMode = blockingMode;
        if (this.getFilter().getPipe() instanceof RecipePipeEntity recipePipe) {
            recipePipe.setBlockingMode(blockingMode);
        }
    }

}
