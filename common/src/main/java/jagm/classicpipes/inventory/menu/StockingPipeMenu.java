package jagm.classicpipes.inventory.menu;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.StockingPipeEntity;
import jagm.classicpipes.inventory.container.Filter;
import jagm.classicpipes.inventory.container.FilterContainer;
import jagm.classicpipes.network.ClientBoundTwoBoolsPayload;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Menu for the stocking pipe. */
public class StockingPipeMenu extends FilterMenu {

    private boolean activeStocking;

    // Client.
    public StockingPipeMenu(int id, Inventory playerInventory, ClientBoundTwoBoolsPayload payload) {
        this(id, playerInventory, new FilterContainer(null, 9, payload.first()), payload.second());
        payload.items().forEach(stackWithSlot -> this.getFilter().setItem(stackWithSlot.slot(), stackWithSlot.stack()));
    }

    // Common.
    public StockingPipeMenu(int id, Inventory playerInventory, Filter filter, boolean activeStocking) {
        super(ClassicPipes.STOCKING_PIPE_MENU, id, filter);
        this.activeStocking = activeStocking;
        for (int j = 0; j < 9; j++) {
            this.addSlot(new FilterSlot(filter, j, 8 + j * 18, 18));
        }
        this.addStandardInventorySlots(playerInventory, 8, 84);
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
            } else if (containerInput == ContainerInput.PICKUP) {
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

    public boolean isActiveStocking() {
        return this.activeStocking;
    }

    public void setActiveStocking(boolean activeStocking) {
        this.activeStocking = activeStocking;
        if (this.getFilter().getPipe() instanceof StockingPipeEntity stockingPipe) {
            stockingPipe.setActiveStocking(activeStocking);
        }
    }

}
