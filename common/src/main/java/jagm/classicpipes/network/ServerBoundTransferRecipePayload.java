package jagm.classicpipes.network;

import jagm.classicpipes.inventory.menu.RecipePipeMenu;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Payload allowing a client to set the whole filter of a recipe pipe at once. Used for JEI recipe transfers.
 * @param recipe Ordered list of item stacks in the filter.
 * @param slots Ordered list of the slots that each of the above stacks should be placed in.
 */
public record ServerBoundTransferRecipePayload(List<ItemStack> recipe, List<Integer> slots) implements SelfHandler {

    public static final Type<ServerBoundTransferRecipePayload> TYPE = new Type<>(MiscUtil.identifier("transfer_recipe"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerBoundTransferRecipePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.collection(ArrayList::new, ItemStack.STREAM_CODEC),
            ServerBoundTransferRecipePayload::recipe,
            ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.INT),
            ServerBoundTransferRecipePayload::slots,
            ServerBoundTransferRecipePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    @Override
    public void handle(Player player) {
        if (player != null && player.containerMenu instanceof RecipePipeMenu menu) {
            // Empty the crafting grid.
            for (int i = 0; i < 10; i++) {
                menu.getSlot(i).set(ItemStack.EMPTY);
            }
            // Refill the crafting grid with received items.
            for (int i = 0; i < this.recipe().size(); i++) {
                menu.getSlot(this.slots().get(i)).set(this.recipe().get(i));
                menu.getSlot(this.slots().get(i)).setChanged();
            }
        }
    }

}
