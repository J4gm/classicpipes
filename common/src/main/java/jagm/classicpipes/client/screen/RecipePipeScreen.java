package jagm.classicpipes.client.screen;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.client.screen.widget.SmallerCheckbox;
import jagm.classicpipes.inventory.menu.RecipePipeMenu;
import jagm.classicpipes.network.ServerBoundBlockingModePayload;
import jagm.classicpipes.network.ServerBoundSlotDirectionPayload;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Screen for the recipe pipe. */
public class RecipePipeScreen extends FilterScreen<RecipePipeMenu> {

    private static final Identifier BACKGROUND = MiscUtil.identifier("textures/gui/container/recipe_pipe.png");
    // Text colours for each ingredient direction.
    private static final ChatFormatting[] DIRECTION_COLOURS = new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.GREEN, ChatFormatting.YELLOW, ChatFormatting.BLUE, ChatFormatting.GRAY, ChatFormatting.RED};

    // Array of buttons for changing the directions of the ingredient slots / result slot.
    private final Button[] slotDirectionButtons;
    // True if the appearance of the buttons needs to be updated to reflect a change of state in the recipe pipe.
    private boolean buttonsNeedUpdate;

    public RecipePipeScreen(RecipePipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 189);
        this.slotDirectionButtons = new Button[10];
        this.inventoryLabelY = this.imageHeight - 94;
        this.buttonsNeedUpdate = true;
    }

    @Override
    protected void init() {
        super.init();
        // Create buttons corresponding to each ingredient slot.
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int slot = j + i * 3;
                Direction slotDirection = this.menu.getSlotDirection(slot);
                this.slotDirectionButtons[slot] = Button.builder(Component.translatable("direction." + ClassicPipes.MOD_ID + ".short." + slotDirection.name().toLowerCase()).withStyle(DIRECTION_COLOURS[slotDirection.get3DDataValue()]), _ -> this.cycleSlotDirection(slot))
                        .bounds(this.leftPos + 9 + j * 12, this.topPos + 25 + i * 12, 12, 12)
                        .build();
            }
        }
        // Create a button corresponding to the result slot.
        Direction slotDirection = this.menu.getSlotDirection(9);
        this.slotDirectionButtons[9] = Button.builder(Component.translatable("direction." + ClassicPipes.MOD_ID + ".short." + slotDirection.name().toLowerCase()).withStyle(DIRECTION_COLOURS[slotDirection.get3DDataValue()]), _ -> this.cycleSlotDirection(9))
                .bounds(this.leftPos + 149, this.topPos + 37, 12, 12)
                .build();
        // Add all buttons.
        for (Button button : this.slotDirectionButtons) {
            this.addRenderableWidget(button);
        }
        // Add one at a time checkbox.
        this.addRenderableWidget(SmallerCheckbox.builder()
                .pos(this.leftPos + 8, this.topPos + 74)
                .onValueChange(this::blockingModeCheckboxChanged)
                .tooltip(Tooltip.create(Component.translatable("tooltip.classicpipes.blocking_mode")))
                .selected(this.getMenu().isBlockingMode())
                .label(Component.translatable("widget.classicpipes.blocking_mode"), this.font)
                .build()
        );
        // Mark for update.
        this.buttonsNeedUpdate = true;
    }

    // Cycle an ingredient slot button to the next available direction.
    private void cycleSlotDirection(int slot) {
        // Get the next direction that the given slot can point towards.
        Direction newDirection = this.minecraft.hasShiftDown() ? this.menu.prevDirection(this.menu.getSlotDirection(slot)) : this.menu.nextDirection(this.menu.getSlotDirection(slot));
        // Set the direction.
        this.menu.setSlotDirection(slot, newDirection);
        this.buttonsNeedUpdate = true;
        // Inform the server that a direction has changed.
        Services.LOADER_SERVICE.sendToServer(new ServerBoundSlotDirectionPayload(this.menu.getPos(), slot, newDirection));
    }

    // Create a tooltip informing the player which direction the hovered slot is pointing.
    private Tooltip createDirectionTooltip(Direction direction, boolean result) {
        return Tooltip.create(Component.translatable(
                "tooltip." + ClassicPipes.MOD_ID + (result ? ".recipe_pipe_result" : ".recipe_pipe_grid"),
                Component.translatable("direction." + ClassicPipes.MOD_ID + "." + direction.name().toLowerCase())
                        .withStyle(DIRECTION_COLOURS[direction.get3DDataValue()])
        ));
    }

    // Check that buttons are correctly marked active and have the correct text and tooltip.
    private void updateButtons() {
        for (int slot = 0; slot < 10; slot++) {
            boolean active = this.menu.slotHasItem(slot) && this.menu.hasAvailableDirections();
            Direction direction = this.menu.getSlotDirection(slot);
            this.slotDirectionButtons[slot].active = active;
            this.slotDirectionButtons[slot].setMessage(active ? Component.translatable("direction." + ClassicPipes.MOD_ID + ".short." + direction.name().toLowerCase()).withStyle(DIRECTION_COLOURS[direction.get3DDataValue()]) : Component.empty());
            this.slotDirectionButtons[slot].setTooltip(active ? createDirectionTooltip(direction, slot == 9) : null);
        }
        this.setFocused(null);
    }

    private void blockingModeCheckboxChanged(SmallerCheckbox checkbox, boolean checked) {
        // Inform the server that the checkbox has changed.
        Services.LOADER_SERVICE.sendToServer(new ServerBoundBlockingModePayload(checked));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        if (this.buttonsNeedUpdate) {
            this.updateButtons();
            this.buttonsNeedUpdate = false;
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTicks);
        this.extractTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void containerTick() {
        this.buttonsNeedUpdate = true;
        super.containerTick();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, (this.imageWidth - this.font.width(this.title)) / 2 - 9, this.titleLabelY, -12566464, false);
        graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, -12566464, false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        int i = (this.width - this.imageWidth) / 2;
        int j = (this.height - this.imageHeight) / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, i, j, 0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        this.buttonsNeedUpdate = true;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.buttonsNeedUpdate = true;
        return super.mouseReleased(event);
    }

}
