package jagm.classicpipes.client.screen;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.inventory.menu.FilterMenu;
import jagm.classicpipes.item.TagLabelItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Base class for screens with an item filter. */
public abstract class FilterScreen<T extends FilterMenu> extends AbstractContainerScreen<T> {

    // Local reference to the item registry for looking up tags.
    private final Registry<Item> itemRegistry;
    // Local cache of the items in a tag.
    private final Map<String, List<Item>> tagCache;
    // Counter used for tag rendering.
    private short tick;

    public FilterScreen(T menu, Inventory playerInventory, Component title, int imageWidth, int imageHeight) {
        super(menu, playerInventory, title, imageWidth, imageHeight);
        Level level = Minecraft.getInstance().level;
        // Retrieve the item registry.
        if (level != null) {
            this.itemRegistry = level.registryAccess().lookupOrThrow(Registries.ITEM);
        } else {
            this.itemRegistry = null;
        }
        this.tagCache = new HashMap<>();
        this.tick = 0;
    }

    /**
     * @return The number of slots in the filter.
     */
    public int filterSlots() {
        return this.getMenu().getFilter().getContainerSize();
    }

    /**
     * Accessible getter for leftPos.
     * @return Left position of the screen.
     */
    public int filterScreenLeft() {
        return this.leftPos;
    }

    /**
     * Accessible getter for topPos.
     * @return Top position of the screen.
     */
    public int filterScreenTop() {
        return this.topPos;
    }

    @Override
    protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
        ItemStack stack = slot.getItem();
        String label = stack.get(ClassicPipes.LABEL_COMPONENT);
        // Render a tag label.
        if (slot.index < this.filterSlots() && stack.getItem() instanceof TagLabelItem && label != null && this.itemRegistry != null) {
            List<Item> itemList;
            if (this.tagCache.containsKey(label)) {
                // Get list of items corresponding to this tag if it has already been looked up.
                itemList = this.tagCache.get(label);
            } else {
                // Get list of items corresponding to this tag from the item registry.
                itemList = new ArrayList<>();
                TagKey<Item> tagKey = TagKey.create(this.itemRegistry.key(), Identifier.parse(label));
                this.itemRegistry.getTagOrEmpty(tagKey).forEach(holder -> itemList.add(holder.value()));
                this.tagCache.put(label, itemList);
            }
            int seed = slot.x + slot.y * this.imageWidth;
            // Every 20 ticks (1 second), get a different item from the tag.
            ItemStack stackToRender = itemList.isEmpty() ? stack : new ItemStack(itemList.get((this.tick / 20) % itemList.size()));
            // Render the item.
            graphics.item(stackToRender, slot.x, slot.y, seed);
            graphics.itemDecorations(this.font, stack, slot.x, slot.y, null);
            graphics.pose().pushMatrix();
            // Render a hash symbol above the item to indicate this is a tag label.
            graphics.text(this.font, "#", slot.x, slot.y, -256, true);
            graphics.pose().popMatrix();
        } else {
            // Render the item normally.
            super.extractSlot(graphics, slot, mouseX, mouseY);
        }
    }

    @Override
    protected void containerTick() {
        this.tick++;
        super.containerTick();
    }

}
