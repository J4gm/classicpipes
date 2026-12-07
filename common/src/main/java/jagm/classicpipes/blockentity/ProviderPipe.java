package jagm.classicpipes.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Interface for pipes that provide items from containers to the network. */
public interface ProviderPipe {

    /**
     * @return The cached list of items held in the adjacent container.
     */
    List<ItemStack> getCache();

    /**
     * Extract the given item from the adjacent container.
     * @param level The current level.
     * @param stack The item stack to extract.
     * @return True if the extraction was successful.
     */
    boolean extractItem(ServerLevel level, ItemStack stack);

    /**
     * @return The position of this pipe.
     */
    BlockPos getProviderPipePos();

    /**
     * Mark the cache to be refreshed at the beginning of the next tick.
     */
    void updateCache();

    /**
     * @return The direction that the pipe is facing.
     */
    Direction getFacing();

}
