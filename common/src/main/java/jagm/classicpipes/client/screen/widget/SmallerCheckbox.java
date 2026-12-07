package jagm.classicpipes.client.screen.widget;

import jagm.classicpipes.util.MiscUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** A small checkbox element used in pipe GUIs. */
public class SmallerCheckbox extends AbstractButton {

    private static final Identifier CHECKBOX_SELECTED_SPRITE = MiscUtil.identifier("widget/checkbox_selected");
    private static final Identifier CHECKBOX_SPRITE = MiscUtil.identifier("widget/checkbox");
    public static final int SIZE = 12;

    // True if this is checked, otherwise false.
    private boolean selected;
    // Method to run when the checkbox is changed.
    private final SmallerCheckbox.OnValueChange onValueChange;
    // Text to render next to the checkbox.
    private final Component label;
    private final Font font;

    public SmallerCheckbox(int x, int y, SmallerCheckbox.OnValueChange onValueChange, boolean selected, Component label, Font font) {
        super(x, y, 0, 0, CommonComponents.EMPTY);
        this.width = SIZE + (font != null ? 2 + font.width(label) : 0);
        this.height = SIZE;
        this.selected = selected;
        this.onValueChange = onValueChange;
        this.label = label;
        this.font = font;
    }

    /**
     * @return A new checkbox builder.
     */
    public static SmallerCheckbox.Builder builder() {
        return new SmallerCheckbox.Builder();
    }

    @Override
    public void onPress(InputWithModifiers modifiers) {
        this.selected = !this.selected;
        this.onValueChange.onValueChange(this, this.selected);
    }

    /**
     * @return True if this checkbox is checked.
     */
    public boolean selected() {
        return this.selected;
    }

    @Override
    public void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
        narrationElementOutput.add(NarratedElementType.TITLE, this.createNarrationMessage());
        if (this.active) {
            if (this.isFocused()) {
                narrationElementOutput.add(NarratedElementType.USAGE, Component.translatable("narration.checkbox.usage.focused"));
            } else {
                narrationElementOutput.add(NarratedElementType.USAGE, Component.translatable("narration.checkbox.usage.hovered"));
            }
        }

    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int x, int y, float partialTicks) {
        // Render the checkbox and its label.
        Identifier spriteLocation = this.selected() ? CHECKBOX_SELECTED_SPRITE : CHECKBOX_SPRITE;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, spriteLocation, this.getX(), this.getY(), SIZE, SIZE, ARGB.white(this.alpha));
        graphics.text(this.font, this.label, this.getX() + SIZE + 2, this.getY() + 3, -12566464, false);
    }

    /** Functional interface for what the checkbox should do when changed. */
    public interface OnValueChange {
        SmallerCheckbox.OnValueChange NOP = (_, _) -> {};
        void onValueChange(SmallerCheckbox checkbox, boolean value);
    }

    public static class Builder {

        private int x = 0;
        private int y = 0;
        private SmallerCheckbox.OnValueChange onValueChange;
        private Tooltip tooltip;
        private boolean selected = false;
        private Component label;
        private Font font;

        Builder() {
            this.onValueChange = SmallerCheckbox.OnValueChange.NOP;
            this.tooltip = null;
            this.label = null;
            this.font = null;
        }

        public SmallerCheckbox.Builder pos(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public SmallerCheckbox.Builder onValueChange(SmallerCheckbox.OnValueChange onValueChange) {
            this.onValueChange = onValueChange;
            return this;
        }

        public SmallerCheckbox.Builder tooltip(Tooltip tooltip) {
            this.tooltip = tooltip;
            return this;
        }

        public SmallerCheckbox.Builder selected(boolean selected) {
            this.selected = selected;
            return this;
        }

        public SmallerCheckbox.Builder label(Component label, Font font) {
            this.label = label;
            this.font = font;
            return this;
        }

        public SmallerCheckbox build() {
            SmallerCheckbox checkbox = new SmallerCheckbox(this.x, this.y, this.onValueChange, this.selected, this.label, this.font);
            checkbox.setTooltip(this.tooltip);
            return checkbox;
        }
    }

}
