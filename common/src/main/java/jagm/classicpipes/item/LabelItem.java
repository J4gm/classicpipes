package jagm.classicpipes.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Base class for label items for pipe filters. */
public abstract class LabelItem extends Item {

    public LabelItem(Properties properties) {
        super(properties);
    }

    /**
     * @param tagStack The tag item in the filter.
     * @param compareStack The stack to check.
     * @return True if the stack matches the tag item.
     */
    public abstract boolean itemMatches(ItemStack tagStack, ItemStack compareStack);

}
