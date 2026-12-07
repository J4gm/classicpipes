package jagm.classicpipes.blockentity;

import net.minecraft.world.item.ItemStack;

/** Interface for pipes which filter items against the contents of an adjacent container. */
public interface MatchingPipe extends OverflowHandlingPipe {

    /**
     * @param stack An item stack to check against the contents of the adjacent container.
     * @return True if the item is in the container, otherwise false.
     */
    boolean matches(ItemStack stack);

    /**
     * @return The pipe entity.
     */
    NetworkedPipeEntity getAsPipe();

    /**
     * Mark the cache to be refreshed at the beginning of the next tick.
     */
    void updateCache();

}
