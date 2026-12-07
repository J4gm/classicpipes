package jagm.classicpipes.network;

import jagm.classicpipes.util.MiscUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.ItemStackWithSlot;

import java.util.ArrayList;
import java.util.List;

/**
 * Payload for sending an item list and a boolean to the client. Used by advanced copper pipes, diamond pipes, and matching pipes.
 * @param items List of items to be sent with this payload.
 * @param value Boolean value to be sent with this payload.
 */
public record ClientBoundBoolPayload(List<ItemStackWithSlot> items, boolean value) {

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientBoundBoolPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.collection(ArrayList::new, MiscUtil.ITEM_STACK_WITH_SLOT_STREAM_CODEC),
            ClientBoundBoolPayload::items,
            ByteBufCodecs.BOOL,
            ClientBoundBoolPayload::value,
            ClientBoundBoolPayload::new
    );

}
