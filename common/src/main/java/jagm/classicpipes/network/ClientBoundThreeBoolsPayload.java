package jagm.classicpipes.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Payload for sending three booleans to the client. Used by the storage pipe.
 * @param first First boolean.
 * @param second Second boolean.
 * @param third Third boolean.
 */
public record ClientBoundThreeBoolsPayload(boolean first, boolean second, boolean third) {

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientBoundThreeBoolsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ClientBoundThreeBoolsPayload::first,
            ByteBufCodecs.BOOL,
            ClientBoundThreeBoolsPayload::second,
            ByteBufCodecs.BOOL,
            ClientBoundThreeBoolsPayload::third,
            ClientBoundThreeBoolsPayload::new
    );

}
