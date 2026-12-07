package jagm.classicpipes.item;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class ModLabelItem extends LabelItem {

    public ModLabelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack targetStack = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (targetStack.isEmpty()) {
            if (level.isClientSide()) {
                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".nothing_in_offhand"));
            }
        } else {
            // Apply the offhand item's mod to the mod label.
            ItemStack labelStack = player.getItemInHand(hand);
            String mod = MiscUtil.modFromItem(targetStack);
            labelStack.set(ClassicPipes.LABEL_COMPONENT, mod);
            if (level.isClientSide()) {
                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".mod_set", Component.literal(Services.LOADER_SERVICE.getModName(mod)).withStyle(ChatFormatting.LIGHT_PURPLE)));
            }
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay, Consumer<Component> tooltipAdder, TooltipFlag flag) {
        String mod = stack.get(ClassicPipes.LABEL_COMPONENT);
        if (mod != null) {
            // Name of the mod currently set on this tag.
            tooltipAdder.accept(Component.literal(Services.LOADER_SERVICE.getModName(mod)).withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            // Item description.
            tooltipAdder.accept(Component.translatable("item." + ClassicPipes.MOD_ID + ".mod_label.desc").withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean itemMatches(ItemStack tagStack, ItemStack compareStack) {
        String mod = tagStack.get(ClassicPipes.LABEL_COMPONENT);
        return mod != null && mod.equals(MiscUtil.modFromItem(compareStack));
    }

}
