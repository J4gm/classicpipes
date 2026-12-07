package jagm.classicpipes.client.screen;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.client.screen.widget.PageButton;
import jagm.classicpipes.inventory.menu.RequestMenu;
import jagm.classicpipes.network.ServerBoundRequestPayload;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.MiscUtil;
import jagm.classicpipes.util.SortingMode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Iterator;

/** Screen for the request pipe and pipe slicer. */
public class RequestScreen extends AbstractContainerScreen<RequestMenu> {

    private static final Identifier BACKGROUND = MiscUtil.identifier("textures/gui/container/request.png");
    private static final WidgetSprites X_BUTTON = new WidgetSprites(MiscUtil.identifier("widget/x"), MiscUtil.identifier("widget/x_hovered"));
    private static final Identifier SLOT_HIGHLIGHT_BACK_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier SLOT_HIGHLIGHT_FRONT_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_front");

    private EditBox searchBar;
    private PageButton prev_page;
    private PageButton next_page;
    private Button sort_type;
    private Button sort_direction;
    private boolean refocus;

    public RequestScreen(RequestMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 222);
        this.refocus = false;
    }

    @Override
    protected void init() {

        super.init();

        // Initialise GUI elements.
        this.searchBar = new EditBox(this.font, this.leftPos + 21, this.topPos + 22, 146, 12, Component.translatable("container.classicpipes.search"));
        this.searchBar.setCanLoseFocus(true);
        this.searchBar.setMaxLength(32);
        this.searchBar.setValue(this.menu.getSearch());
        this.searchBar.setTextColor(-1);
        this.searchBar.setTextColorUneditable(-1);
        this.searchBar.setBordered(false);
        this.searchBar.setResponder(this.menu::setSearch);
        this.searchBar.setEditable(true);
        this.prev_page = new PageButton(this.width / 2 - 48 - 8, this.topPos + 180, true, false, _ -> this.changePage(-1));
        this.next_page = new PageButton(this.width / 2 + 48, this.topPos + 180, false, this.menu.getMaxPage() > 0, _ -> this.changePage(1));
        this.sort_type = Button.builder(this.menu.getSortingMode().getType(), this::changeSortType).bounds(this.width / 2 - 25, this.topPos + 198, 50, 16).build();
        this.sort_direction = Button.builder(this.menu.getSortingMode().getDirection(), this::changeSortDirection).bounds(this.width / 2 + 27, this.topPos + 198, 50, 16).build();

        // Add GUI elements.
        this.addRenderableWidget(this.sort_type);
        this.addRenderableWidget(this.sort_direction);
        this.addRenderableWidget(this.searchBar);
        this.addRenderableWidget(this.prev_page);
        this.addRenderableWidget(this.next_page);
        this.addRenderableWidget(new ImageButton(this.leftPos + this.imageWidth - 12, this.topPos + 5, 7, 7, X_BUTTON, _ -> this.onClose()));

    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        this.updatePageButtons();
        this.extractContents(graphics, mouseX, mouseY, partialTicks);
        this.extractTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractContents(graphics, mouseX, mouseY, partialTicks);
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) this.leftPos, (float) this.topPos);
        // Render the highlight behind the hovered slot.
        this.hoveredSlot = this.getHoveredSlot(mouseX, mouseY);
        if (this.hoveredSlot != null && this.hoveredSlot.isHighlightable()) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_HIGHLIGHT_BACK_SPRITE, this.hoveredSlot.x - 4, this.hoveredSlot.y - 4, 24, 24);
        }
        // Render the actual content of the slots.
        this.extractSlots(graphics, mouseX, mouseY);
        // Render the highlight in front of the hovered slot.
        if (this.hoveredSlot != null && this.hoveredSlot.isHighlightable()) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_HIGHLIGHT_FRONT_SPRITE, this.hoveredSlot.x - 4, this.hoveredSlot.y - 4, 24, 24);
        }
        graphics.pose().popMatrix();
    }

    private Slot getHoveredSlot(double mouseX, double mouseY) {
        Iterator<Slot> iterator = this.menu.displaySlots.iterator();
        Slot slot;
        do {
            if (!iterator.hasNext()) {
                return null;
            }
            slot = iterator.next();
        } while (!slot.isActive() || !this.isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY));
        return slot;
    }

    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (Slot slot : this.menu.displaySlots) {
            if (slot.isActive()) {
                this.extractSlot(graphics, slot, mouseX, mouseY);
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        int i = (this.width - this.imageWidth) / 2;
        int j = (this.height - this.imageHeight) / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, i, j, 0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, -12566464, false);
        Component pageIndicator = Component.translatable("widget." + ClassicPipes.MOD_ID + ".page", this.menu.getPage() + 1, this.menu.getMaxPage() + 1);
        graphics.text(this.font, pageIndicator, (this.imageWidth - this.font.width(pageIndicator)) / 2, 182, -12566464, false);
        Component sortBy = Component.translatable("widget." + ClassicPipes.MOD_ID + ".sort_by");
        graphics.text(this.font, sortBy, this.imageWidth / 2 - 29 - this.font.width(sortBy), 202, -12566464, false);
    }

    @Override
    protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
        ItemStack stack = slot.getItem();
        int seed = slot.x + slot.y * this.imageWidth;
        graphics.item(stack, slot.x, slot.y, seed);
        if (!stack.isEmpty()) {
            graphics.pose().pushMatrix();
            this.extractItemBar(graphics, stack, slot.x, slot.y);
            this.extractItemCount(graphics, this.font, stack, slot.x, slot.y, this.menu.itemCraftable(stack));
            graphics.pose().popMatrix();
        }
    }

    // Render the damage bar beneath an item.
    private void extractItemBar(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
        if (stack.isBarVisible()) {
            int i = x + 2;
            int j = y + 13;
            graphics.fill(RenderPipelines.GUI, i, j, i + 13, j + 2, -16777216);
            graphics.fill(RenderPipelines.GUI, i, j, i + stack.getBarWidth(), j + 1, ARGB.opaque(stack.getBarColor()));
        }
    }

    // Render the count of an item.
    private void extractItemCount(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int x, int y, boolean craftable) {
        // Craftable stacks have an extra item to get around the fact the game doesn't like empty item stacks, so get rid of that here.
        int count = stack.getCount() - (craftable ? 1 : 0);
        // Get the string that should be rendered where the item count normally goes.
        String s = stringForCount(count);
        // The colour of the number.
        int colour = colourForCount(count);
        // The scale at which to render the item count.
        float countScale = 1.0F;
        final int guiScale = this.minecraft.getWindow().getGuiScale();
        int numerator = guiScale;
        // Shrink the count scale until it fits in a single slot, or it has reached single-pixel scale. This shrinks large numbers to fit in the GUI.
        while (font.width(s) * countScale > 16 && numerator > 1) {
            numerator--;
            countScale = (float) numerator / guiScale;
        }
        // Full-scale numbers are rendered a pixel to the right of the item like usual, but shrunken numbers are more legible if moved to be within the slot.
        int slotOffset = countScale == 1.0F ? 17 : 16;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + slotOffset, y + slotOffset);
        graphics.pose().scale(countScale);
        // Render the count. Since the graphics was rescaled, 8 is the height of the text at any scale.
        graphics.text(font, s, -font.width(s), -8, colour, true);
        graphics.pose().popMatrix();
    }

    private static int colourForCount(int count) {
        // Yellow if the stack is empty, otherwise white like usual.
        return count == 0 ? -256 : -1;
    }

    private static String stringForCount(int count) {
        // Shortens large numbers, so they'll fit in the small space beneath an item.
        if (count == 0) {
            return "+"; // For missing but craftable items.
        } else if (count < 1000) {
            return String.valueOf(count); // e.g. 999
        } else if (count < 10000) {
            return String.format("%.1f", (float) count / 1000 - 0.049F) + "K"; // e.g. 9.9K
        } else if (count < 1000000) {
            return count / 1000 + "K"; // e.g. 999K
        } else if (count < 10000000) {
            return String.format("%.1f", (float) count / 1000000 - 0.049F) + "M"; // e.g. 9.9M
        } else if (count < 1000000000) {
            return count / 1000000 + "M"; // e.g. 999M
        } else if (count < Integer.MAX_VALUE) {
            return String.format("%.1f", (float) count / 1000000000 - 0.049F) + "B"; // e.g. 1.9B
        } else {
            return "MAX"; // For situations where the network contains more than the maximum integer value of an item, or for some modded infinite storages.
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        this.setFocused(null);
        Slot slot = this.getHoveredSlot(event.x(), event.y());
        if (slot != null) {
            ItemStack toRequest = slot.getItem();
            // If the player clicked an item.
            if (!toRequest.isEmpty()) {
                boolean craftable = this.menu.itemCraftable(toRequest);
                // Shift-clicking or right-clicking are shortcuts.
                if (event.hasShiftDown() || event.button() == 1) {
                    // Get the amount to request. The minimum of a full stack or the amount in the network if shift-clicked, a single item if right-clicked.
                    int amount = event.hasShiftDown() ? Math.min(toRequest.getCount() - (craftable ? 1 : 0), toRequest.getMaxStackSize()) : 1;
                    if (amount > 0) {
                        // Request the item.
                        Services.LOADER_SERVICE.sendToServer(new ServerBoundRequestPayload(toRequest.copyWithCount(amount), this.menu.getRequestPos()));
                        // Shrink the stack locally, so it immediately renders with a smaller count before the server sends the change.
                        toRequest.shrink(amount);
                        // Re-sort the item list.
                        this.menu.update();
                    }
                } else {
                    // Open the submenu to request a specific amount of the item.
                    this.minecraft.gui.setScreen(new RequestAmountScreen(toRequest, this, craftable));
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected void setInitialFocus() {
        this.setInitialFocus(this.searchBar);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.input() == 256 && this.minecraft.player != null) {
            this.minecraft.player.closeContainer();
        }
        return this.searchBar.keyPressed(event) || this.searchBar.canConsumeInput() || super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Scrolling changes the page.
        this.menu.changePage((int) -scrollY);
        return true;
    }

    private void changePage(int increment) {
        this.menu.changePage(increment);
        this.refocus = true;
    }

    private void updatePageButtons() {
        // Grey out the page buttons if they can't be used.
        this.prev_page.active = this.menu.getPage() > 0;
        this.next_page.active = this.menu.getPage() < this.menu.getMaxPage();
        // Refocus the search bar.
        if (this.refocus) {
            this.setFocused(this.searchBar);
            this.refocus = false;
        }
    }

    private void changeSortType(Button button) {
        SortingMode nextMode = this.minecraft.hasShiftDown() ? this.menu.getSortingMode().prevType() : this.menu.getSortingMode().nextType();
        this.sort_type.setMessage(nextMode.getType());
        this.sort_direction.setMessage(nextMode.getDirection());
        // The menu will handle informing the server.
        this.menu.setSortingMode(nextMode);
        this.refocus = true;
    }

    private void changeSortDirection(Button button) {
        SortingMode nextMode = this.menu.getSortingMode().otherDirection();
        this.sort_type.setMessage(nextMode.getType());
        this.sort_direction.setMessage(nextMode.getDirection());
        // The menu will handle informing the server.
        this.menu.setSortingMode(nextMode);
        this.refocus = true;
    }

}
