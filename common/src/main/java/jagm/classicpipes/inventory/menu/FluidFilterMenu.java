package jagm.classicpipes.inventory.menu;

import jagm.classicpipes.inventory.container.Filter;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FluidWithData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Menu with a fluid filter. */
public abstract class FluidFilterMenu extends FilterMenu {

    protected FluidFilterMenu(MenuType<?> menuType, int id, Filter filter) {
        super(menuType, id, filter);
    }

    @Override
    public void clicked(int index, int button, ContainerInput containerInput, Player player) {
        if (index >= this.getFilter().getContainerSize() || index < 0 || containerInput.equals(ContainerInput.CLONE)) {
            // Handle a click normally if it's anywhere outside the filter or if the player is cloning the fluid item in creative mode.
            super.clicked(index, button, containerInput, player);
        } else {
            Slot slot = this.slots.get(index);
            if ((containerInput == ContainerInput.PICKUP || containerInput == ContainerInput.QUICK_MOVE) && (button == 0 || button == 1)) {
                if (this.getCarried().isEmpty() || containerInput == ContainerInput.QUICK_MOVE) {
                    // Remove the item if it is shift-clicked or the cursor is not carrying an item.
                    slot.remove(1);
                    slot.setChanged();
                } else {
                    // Otherwise replace the item with the item carried by the cursor, as long as it is a valid fluid item.
                    FluidWithData fluid = Services.LOADER_SERVICE.getFluidFromStack(this.getCarried());
                    if (!fluid.isBlank()) {
                        slot.set(fluid.getBucketStack());
                        slot.setChanged();
                    }
                }
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            if (index < this.getFilter().getContainerSize()) {
                // Remove a filter item if it is shift-clicked.
                slot.remove(1);
                slot.setChanged();
            } else {
                // If the quick-moved item was in the inventory, copy it to the first empty slot in the filter.
                FluidWithData fluid = Services.LOADER_SERVICE.getFluidFromStack(slot.getItem());
                if (!fluid.isBlank()) {
                    for (int i = 0; i < this.getFilter().getContainerSize(); i++) {
                        if (!this.slots.get(i).hasItem()) {
                            Slot toSlot = this.slots.get(i);
                            toSlot.set(fluid.getBucketStack());
                            toSlot.setChanged();
                            break;
                        }
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

}
