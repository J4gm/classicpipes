package jagm.classicpipes.item;

import jagm.classicpipes.ClassicPipes;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class TagLabelItem extends LabelItem {

    public TagLabelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack targetStack = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        // Collect the offhand item's tags into a list of strings.
        List<String> tags = new ArrayList<>();
        for (TagKey<Item> tagKey : targetStack.tags().toList()) {
            tags.add(tagKey.location().toString());
        }
        if (targetStack.isEmpty()) {
            // If the player has no offhand item.
            if (level.isClientSide()) {
                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".nothing_in_offhand"));
            }
        } else if (tags.isEmpty()) {
            // If the offhand item has no tags.
            if (level.isClientSide()) {
                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".no_tags_in_hand"));
            }
        } else {
            ItemStack labelStack = player.getItemInHand(hand);
            String currentTag = labelStack.get(ClassicPipes.LABEL_COMPONENT);
            if (currentTag == null || !tags.contains(currentTag)) {
                // If the label item has no tag set, or has a tag not possessed by the offhand item, set its tag to the first tag of the offhand item.
                labelStack.set(ClassicPipes.LABEL_COMPONENT, tags.getFirst());
                if (level.isClientSide()) {
                    player.sendSystemMessage(tagSetMessage(tags.getFirst()));
                }
            } else {
                // Otherwise set it to the next offhand item tag after the one currently set.
                for (int i = 0; i < tags.size(); i++) {
                    if (tags.get(i).equals(currentTag)) {
                        String tag = tags.get((i + 1) % tags.size());
                        labelStack.set(ClassicPipes.LABEL_COMPONENT, tag);
                        if (level.isClientSide()) {
                            player.sendSystemMessage(tagSetMessage(tag));
                        }
                        break;
                    }
                }
            }
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResult.SUCCESS;
    }

    // Get a chat message which translates the tag name if it has a translation.
    private Component tagSetMessage(String tag) {
        MutableComponent tagTranslation = Component.translatableWithFallback(labelToTranslationKey(tag), "");
        if (tagTranslation.getString().isEmpty()) {
            return Component.translatable("chat." + ClassicPipes.MOD_ID + ".tag_set", Component.literal("#" + tag).withStyle(ChatFormatting.YELLOW));
        } else {
            return Component.translatable("chat." + ClassicPipes.MOD_ID + ".tag_set_translatable", Component.literal("#" + tag).withStyle(ChatFormatting.YELLOW), tagTranslation.withStyle(ChatFormatting.YELLOW));
        }
    }

    // Get a tag's translation key from its stringified resource location.
    public static String labelToTranslationKey(String label) {
        String[] split = label.split(":");
        if (split.length < 2) {
            return "tag.item.minecraft." + label.replace("/", ".");
        } else {
            return "tag.item." + split[0] + "." + split[1].replace("/", ".");
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay, Consumer<Component> tooltipAdder, TooltipFlag flag) {
        String tag = stack.get(ClassicPipes.LABEL_COMPONENT);
        if (tag != null) {
            // Name and translated name of the tag on this label.
            MutableComponent tagTranslation = Component.translatableWithFallback(labelToTranslationKey(tag), "");
            if (!tagTranslation.getString().isEmpty()) {
                tooltipAdder.accept(tagTranslation.withStyle(ChatFormatting.YELLOW));
            }
            tooltipAdder.accept(Component.literal("#" + tag).withStyle(ChatFormatting.YELLOW));
        } else {
            // Default description text.
            tooltipAdder.accept(Component.translatable("item." + ClassicPipes.MOD_ID + ".tag_label.desc").withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean itemMatches(ItemStack tagStack, ItemStack compareStack) {
        String tag = tagStack.get(ClassicPipes.LABEL_COMPONENT);
        if (tag != null) {
            for (TagKey<Item> tagKey : compareStack.tags().toList()) {
                if (tag.equals(tagKey.location().toString())) {
                    return true;
                }
            }
        }
        return false;
    }

}
