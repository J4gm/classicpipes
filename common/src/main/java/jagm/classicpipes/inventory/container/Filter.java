package jagm.classicpipes.inventory.container;

import jagm.classicpipes.blockentity.PipeEntity;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Interface for containers that include a pipe filter. */
public interface Filter extends Container {

    void setMatchComponents(boolean matchComponents);

    boolean shouldMatchComponents();

    /**
     * @return The pipe associated with this instance.
     */
    PipeEntity getPipe();

    /**
     * @return A list of ItemStackWithSlot objects corresponding to the stacks in each slot of the filter, excluding empty slots.
     */
    default List<ItemStackWithSlot> getItemStacksForPayload() {
        List<ItemStackWithSlot> stacks = new ArrayList<>();
        for (int slot = 0; slot < this.getContainerSize(); slot++) {
            ItemStack stack = this.getItem(slot);
            if (!stack.isEmpty()) {
                stacks.add(new ItemStackWithSlot(slot, stack));
            }
        }
        return stacks;
    }

    /** Enumeration for types of match results;
     * ITEM if there was an exact item match,
     * TAG if there was a tag label match,
     * MOD if there was a mod label match,
     * FALSE if there was no match. */
    enum MatchingResult {

        ITEM(true),
        TAG(true),
        MOD(true),
        FALSE(false);

        public final boolean matches;

        MatchingResult(boolean matches) {
            this.matches = matches;
        }

    }

}
