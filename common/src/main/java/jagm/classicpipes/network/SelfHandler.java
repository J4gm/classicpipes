package jagm.classicpipes.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;

/** Interface for payloads that handle themselves when received. */
public interface SelfHandler extends CustomPacketPayload {

    /**
     * What should be done when the payload is received.
     * @param player The player sending (to server) or receiving (to client) the payload.
     */
    void handle(Player player);

}
