package jagm.classicpipes.blockentity;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Interface for pipes which reroute items to default routes when they are full. */
public interface OverflowHandlingPipe {

    /**
     * Mark a particular item as not fitting in an adjacent container.
     * @param stack The item stack to be marked.
     * @param direction The direction of the full container.
     */
    void markCannotFit(ItemStack stack, Direction direction);

    /**
     * @param stack The stack to check.
     * @return False if a stack has been marked as not fitting in an adjacent container, otherwise true.
     */
    boolean itemCanFit(ItemStack stack);

}
