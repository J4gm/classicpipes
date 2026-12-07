package jagm.classicpipes.inventory.menu;

import jagm.classicpipes.inventory.container.Filter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Menu with an item filter. */
public abstract class FilterMenu extends AbstractContainerMenu {

    private final Filter filter;

    protected FilterMenu(MenuType<?> menuType, int id, Filter filter) {
        super(menuType, id);
        this.filter = filter;
    }

    @Override
    public void clicked(int index, int button, ContainerInput containerInput, Player player) {
        if (index >= this.filter.getContainerSize() || index < 0 || containerInput.equals(ContainerInput.CLONE)) {
            // Handle a click normally if it's anywhere outside the filter or if the player is cloning the item in creative mode.
            super.clicked(index, button, containerInput, player);
        } else {
            // This behaviour only handles stack size 1 in the filter. Stocking and recipe pipes override it.
            Slot slot = this.slots.get(index);
            if ((containerInput == ContainerInput.PICKUP || containerInput == ContainerInput.QUICK_MOVE) && (button == 0 || button == 1)) {
                if (this.getCarried().isEmpty() || containerInput == ContainerInput.QUICK_MOVE) {
                    // Remove the item if it is shift-clicked or the cursor is not carrying an item.
                    slot.remove(1);
                } else {
                    // Otherwise replace the item with the item carried by the cursor.
                    slot.set(this.getCarried().copyWithCount(1)); //copyWithCount handles the empty case.
                }
                slot.setChanged();
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            if (index < this.filter.getContainerSize()) {
                // Remove a filter item if it is shift-clicked.
                slot.remove(1);
                slot.setChanged();
            } else {
                // If the quick-moved item was in the inventory, copy it to the first empty slot in the filter.
                for (int i = 0; i < this.filter.getContainerSize(); i++) {
                    if (!this.slots.get(i).hasItem()) {
                        Slot toSlot = this.slots.get(i);
                        toSlot.set(slot.getItem().copyWithCount(1));
                        toSlot.setChanged();
                        break;
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot.container != this.filter;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.filter.stillValid(player);
    }

    public Filter getFilter() {
        return this.filter;
    }

}
