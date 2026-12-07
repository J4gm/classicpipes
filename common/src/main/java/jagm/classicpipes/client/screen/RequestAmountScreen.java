package jagm.classicpipes.client.screen;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.client.screen.widget.IncreaseButton;
import jagm.classicpipes.network.ServerBoundRequestPayload;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/** Screen that shows up after you click an item in the request screen. */
public class RequestAmountScreen extends Screen {

    private static final int IMAGE_WIDTH = 176;
    private static final int IMAGE_HEIGHT = 96;
    // Position to render the item being requested.
    private static final int ITEM_X = 62;
    private static final int ITEM_Y = 36;
    // Maximum value of count.
    private static final int MAX_REQUEST = 999;
    private static final Identifier BACKGROUND = MiscUtil.identifier("textures/gui/container/request_amount.png");

    // The request screen that the player got here from.
    private final RequestScreen previousScreen;
    // The item being requested.
    private final ItemStack stack;
    // True if the item is craftable and should not be limited to the number of the item in the network.
    private final boolean craftable;
    // Local position variables.
    private int leftPos;
    private int topPos;
    // Amount of items being requested.
    private int count;
    // Buttons for increasing and decreasing the amounts.
    private IncreaseButton increase;
    private IncreaseButton decrease;

    protected RequestAmountScreen(ItemStack stack, RequestScreen previousScreen, boolean craftable) {
        super(Component.translatable("container." + ClassicPipes.MOD_ID + ".request.amount"));
        this.stack = stack;
        this.previousScreen = previousScreen;
        this.craftable = craftable;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - IMAGE_WIDTH) / 2;
        this.topPos = (this.height - IMAGE_HEIGHT) / 2;
        this.count = 1;
        this.increase = new IncreaseButton(this.leftPos + ITEM_X + 38, this.topPos + 26, false, this.stack.getCount() > 1 || this.craftable, _ -> this.changeCount(this.minecraft.hasShiftDown() ? 10 : 1));
        this.decrease = new IncreaseButton(this.leftPos + ITEM_X + 38, this.topPos + 54, true, false, _ -> this.changeCount(this.minecraft.hasShiftDown() ? -10 : -1));
        // Add cancel and request buttons.
        this.addRenderableWidget(Button.builder(Component.translatable("widget." + ClassicPipes.MOD_ID + ".cancel"), _ -> this.onClose()).bounds(this.leftPos + 16, this.topPos + 72, 70, 16).build());
        this.addRenderableWidget(Button.builder(Component.translatable("widget." + ClassicPipes.MOD_ID + ".request"), _ -> {
            // Send the request to the server and close the GUI.
            Services.LOADER_SERVICE.sendToServer(new ServerBoundRequestPayload(this.stack.copyWithCount(this.count), this.previousScreen.getMenu().getRequestPos()));
            this.previousScreen.onClose();
        }).bounds(this.leftPos + 90, this.topPos + 72, 70, 16).build());
        this.addRenderableWidget(this.increase);
        this.addRenderableWidget(this.decrease);
    }

    private void changeCount(int increment) {
        this.count += increment;
        // Clamp the value.
        if (this.count < 1) {
            this.count = 1;
        }
        if (this.count > this.stack.getCount() && !this.craftable) {
            this.count = this.stack.getCount();
        }
        if (this.count > MAX_REQUEST) {
            this.count = MAX_REQUEST;
        }
        // Calculate which of the buttons should be active.
        this.decrease.active = this.count > 1;
        this.increase.active = this.count < this.stack.getCount() || (this.craftable && this.count < MAX_REQUEST);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTicks);
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.leftPos, this.topPos);
        // Render item.
        graphics.item(this.stack, ITEM_X, ITEM_Y);
        // Render damage bar.
        if (this.stack.isBarVisible()) {
            int i = ITEM_X + 2;
            int j = ITEM_Y + 13;
            graphics.fill(RenderPipelines.GUI, i, j, i + 13, j + 2, -16777216);
            graphics.fill(RenderPipelines.GUI, i, j, i + stack.getBarWidth(), j + 1, ARGB.opaque(stack.getBarColor()));
        }
        // Render title.
        graphics.text(this.font, this.title, (IMAGE_WIDTH - this.font.width(this.title)) / 2, 6, -12566464, false);
        // Render count.
        Component countComponent = Component.literal(String.valueOf(this.count));
        graphics.text(this.font, countComponent, ITEM_X + 45 - this.font.width(countComponent) / 2, ITEM_Y + 4, -12566464, false);
        // Render tooltip if hovering over the item.
        if (this.isHovering(ITEM_X, ITEM_Y, 16, 16, mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(this.font, getTooltipFromItem(this.minecraft, this.stack), this.stack.getTooltipImage(), mouseX, mouseY, this.stack.get(DataComponents.TOOLTIP_STYLE));
        }
        graphics.pose().popMatrix();
    }

    // Check if the mouse is hovering over the given rectangle.
    private boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        mouseX -= this.leftPos;
        mouseY -= this.topPos;
        return mouseX >= (double)(x - 1) && mouseX < (double)(x + width + 1) && mouseY >= (double)(y - 1) && mouseY < (double)(y + height + 1);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        this.extractTransparentBackground(graphics);
        int i = (this.width - IMAGE_WIDTH) / 2;
        int j = (this.height - IMAGE_HEIGHT) / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, i, j, 0.0F, 0.0F, IMAGE_WIDTH, IMAGE_HEIGHT, 256, 256);
    }

    @Override
    public void onClose() {
        // Return to the request screen.
        this.minecraft.gui.setScreen(this.previousScreen);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (super.keyPressed(event)) {
            return true;
        } else if (this.minecraft.options.keyInventory.matches(event)) {
            this.onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Scrolling changes the count, holding shift makes it increase/decrease ten times as fast.
        this.changeCount((int) (this.minecraft.hasShiftDown() ? 10 * scrollY : scrollY));
        return true;
    }

}
