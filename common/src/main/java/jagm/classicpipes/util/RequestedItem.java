package jagm.classicpipes.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import jagm.classicpipes.blockentity.NetworkedPipeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/** Object holding an item that has been requested from a pipe network. */
public class RequestedItem {

    private static final short TIMEOUT = 24000;
    public static final Codec<RequestedItem> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            MiscUtil.UNLIMITED_STACK_CODEC.fieldOf("item").orElse(ItemStack.EMPTY).forGetter(RequestedItem::getStack),
            BlockPos.CODEC.fieldOf("destination").orElse(BlockPos.ZERO).forGetter(RequestedItem::getDestination),
            Codec.STRING.fieldOf("player").orElse("").forGetter(RequestedItem::getPlayerName)
    ).apply(instance, RequestedItem::new));

    private final ItemStack stack;
    private final BlockPos destination;
    private final String playerName;
    private short age;

    public RequestedItem(ItemStack stack, BlockPos destination, String playerName) {
        this.stack = stack;
        this.destination = destination;
        this.playerName = playerName;
        this.age = 0;
    }

    /**
     * Send a chat message to the player associated with this request.
     * @param level The current level.
     * @param component The message to send.
     */
    public void sendMessage(ServerLevel level, Component component) {
        List<ServerPlayer> players = level.getPlayers(player -> player.getPlainTextName().equals(this.playerName));
        if (!players.isEmpty()) {
            players.getFirst().sendSystemMessage(component);
        }
    }

    /**
     * @param pipeItem A pipe item item.
     * @param matchComponents True if the match must be the exact same item.
     * @return True if the given item matches this request's item.
     */
    public boolean matches(ItemInPipe pipeItem, boolean matchComponents) {
        return this.matches(pipeItem.getStack(), matchComponents);
    }

    /**
     * @param stack An item stack.
     * @param matchComponents True if the match must be the exact same item.
     * @return True if the given item stack matches this request's item.
     */
    public boolean matches(ItemStack stack, boolean matchComponents) {
        return matchComponents ? ItemStack.isSameItemSameComponents(stack, this.stack) : ItemStack.isSameItem(stack, this.stack);
    }

    /**
     * @param anotherItem A requested item.
     * @param matchComponents True if the match must be the exact same item.
     * @return True if the given item matches this request's item.
     */
    public boolean matches(RequestedItem anotherItem, boolean matchComponents) {
        return this.playerName.equals(anotherItem.playerName) && this.destination.equals(anotherItem.destination) && this.matches(anotherItem.stack, matchComponents);
    }

    /**
     * @param level The current level.
     * @return The pipe entity at the target destination of this request.
     */
    public NetworkedPipeEntity getTarget(Level level) {
        BlockEntity target = level.getBlockEntity(this.destination);
        if (target instanceof NetworkedPipeEntity) {
            return (NetworkedPipeEntity) target;
        }
        return null;
    }

    /**
     * @return The amount of the item that hasn't yet been delivered.
     */
    public int getAmountRemaining() {
        return this.stack.getCount();
    }

    /**
     * Reduce this request's remaining item count and reset its timeout.
     * @param amount The amount of the item that arrived at its destination.
     */
    public void arrived(int amount) {
        this.age = 0;
        this.stack.shrink(amount);
    }

    /**
     * @return True if this request has timed out.
     */
    public boolean timedOut() {
        this.age++;
        return this.age > TIMEOUT;
    }

    /**
     * @return True if this request has been fulfilled.
     */
    public boolean isDelivered() {
        return this.stack.getCount() <= 0;
    }

    public ItemStack getStack() {
        return this.stack;
    }

    public BlockPos getDestination() {
        return this.destination;
    }

    private String getPlayerName() {
        return this.playerName;
    }

}
