package jagm.classicpipes.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.predicates.ContextAwarePredicate;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** Advancement trigger for when the player requests an item from a pipe network. */
public class RequestItemTrigger extends SimpleCriterionTrigger<RequestItemTrigger.RequestItemTriggerInstance> {

    /**
     * Fire the request item trigger.
     * @param player The player requesting the item.
     * @param stack The item being requested.
     * @param uniqueItemsCrafted The number of unique items scheduled to be crafted during this request.
     */
    public void trigger(ServerPlayer player, ItemStack stack, int uniqueItemsCrafted) {
        this.trigger(player, instance -> instance.matches(stack, uniqueItemsCrafted));
    }

    @Override
    public Codec<RequestItemTriggerInstance> codec() {
        return RequestItemTriggerInstance.CODEC;
    }

    /** Advancement trigger instance for when the player requests an item from a pipe network. */
    public record RequestItemTriggerInstance(Optional<ContextAwarePredicate> player, Optional<ItemPredicate> item, Optional<MinMaxBounds.Ints> uniqueItemsCrafted) implements SimpleCriterionTrigger.SimpleInstance {

        public static final Codec<RequestItemTriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(RequestItemTriggerInstance::player),
                ItemPredicate.CODEC.optionalFieldOf("item").forGetter(RequestItemTriggerInstance::item),
                MinMaxBounds.Ints.CODEC.optionalFieldOf("unique_items_crafted").forGetter(RequestItemTriggerInstance::uniqueItemsCrafted)

        ).apply(instance, RequestItemTriggerInstance::new));

        public boolean matches(ItemStack stack, int uniqueItemsCrafted) {
            if (this.item().isEmpty() || this.item().get().test(stack)) {
                return this.uniqueItemsCrafted().isEmpty() || this.uniqueItemsCrafted().get().matches(uniqueItemsCrafted);
            }
            return false;
        }
    }

}
