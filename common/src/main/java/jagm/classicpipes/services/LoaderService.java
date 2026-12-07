package jagm.classicpipes.services;

import com.mojang.datafixers.util.Either;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.blockentity.ItemPipeEntity;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.FluidWithData;
import jagm.classicpipes.util.ItemInPipe;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.function.TriFunction;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Interface for loader-specific services. */
public interface LoaderService {

    /**
     * Create a block entity type.
     * @param blockEntitySupplier Constructor for the block entity.
     * @param validBlocks Array of blocks that the block entity can be applied to.
     * @return Block entity type for the block entity.
     * @param <B> Type of the block entity.
     */
    <B extends BlockEntity> BlockEntityType<B> createBlockEntityType(BiFunction<BlockPos, BlockState, B> blockEntitySupplier, Block... validBlocks);

    /**
     * Create a menu type that requires additional data when opened.
     * @param menuSupplier Constructor for the menu.
     * @param codec Codec for encoding/decoding additional menu data.
     * @return Menu type for the given menu.
     * @param <M> Type of the menu.
     * @param <D> Type of the additional menu data.
     */
    <M extends AbstractContainerMenu, D> MenuType<M> createMenuType(TriFunction<Integer, Inventory, D, M> menuSupplier, StreamCodec<RegistryFriendlyByteBuf, D> codec);

    /**
     * Create a menu type not requiring additional data when opened.
     * @param menuSupplier Constructor for the menu.
     * @return Menu type for the given menu.
     * @param <M> Type of the menu.
     */
    <M extends AbstractContainerMenu> MenuType<M> createSimpleMenuType(BiFunction<Integer, Inventory, M> menuSupplier);

    /**
     * Open a menu requiring additional data.
     * @param player The player who is opening the menu.
     * @param menuProvider The instance providing the menu.
     * @param payload Additional data for opening the menu.
     * @param codec Codec for encoding/decoding the additional data.
     * @param <D> Type of the additional menu data.
     */
    <D> void openMenu(ServerPlayer player, MenuProvider menuProvider, D payload, StreamCodec<RegistryFriendlyByteBuf, D> codec);

    /**
     * Send a payload from the client to the server.
     * @param payload The payload to send.
     */
    void sendToServer(CustomPacketPayload payload);

    /**
     * Send a payload from the server to the client.
     * @param player The player whose client should receive the payload.
     * @param payload The payload to send.
     */
    void sendToClient(ServerPlayer player, CustomPacketPayload payload);

    /**
     * @param level The current level.
     * @param containerPos The position to check for a container.
     * @param face The side of the block to check for access.
     * @return True if there is an accessible container with an accessible face in the given direction.
     */
    boolean canAccessContainer(Level level, BlockPos containerPos, Direction face);

    /**
     * Attempt to place an item stack from a pipe into a container, modifying the pipe item to contain anything that is left over afterward.
     * @param pipe The pipe inserting the item.
     * @param level The current level.
     * @param pipePos The position of the pipe inserting the item.
     * @param pipeState The block state of the pipe inserting the item.
     * @param item The item being inserted.
     * @return True if the entire item was inserted and can be safely deleted from the pipe.
     */
    boolean handleItemInsertion(ItemPipeEntity pipe, ServerLevel level, BlockPos pipePos, BlockState pipeState, ItemInPipe item);

    /**
     * Remove an item stack from a container and place it into a pipe that is extracting that item.
     * @param pipe The pipe extracting the item.
     * @param pipeState The block state of the pipe extracting the item.
     * @param level The current level.
     * @param containerPos The position of the adjacent container.
     * @param face The face that is being extracted from.
     * @param amount The amount the pipe is trying to extract.
     * @param predicate Conditions that the item being extracted must match.
     * @return True if any item was successfully extracted.
     */
    boolean handleItemExtraction(ItemPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<ItemStack> predicate);

    /**
     * @param level The current level.
     * @param pos The position of the container.
     * @param face The face of the container being extracted from.
     * @return The list of items in a container that could be extracted by a pipe.
     */
    List<ItemStack> getExtractableContainerItems(ServerLevel level, BlockPos pos, Direction face);

    /**
     * @param level The current level.
     * @param pos The position of the container.
     * @param face The face of the container being accessed.
     * @return The list of all items in a container, regardless of whether they can be extracted.
     */
    List<ItemStack> getAllContainerItems(ServerLevel level, BlockPos pos, Direction face);

    /**
     * Extract a target item stack from a container into a pipe.
     * @param pipe The pipe to extract into.
     * @param level The current level.
     * @param containerPos The position of the container.
     * @param face The face to extract from.
     * @param stack The target item stack.
     * @return True if the whole item stack was successfully extracted.
     */
    boolean extractSpecificItem(ItemPipeEntity pipe, ServerLevel level, BlockPos containerPos, Direction face, ItemStack stack);

    /**
     * @param modId The ID of a mod.
     * @return The user-facing name of the mod.
     */
    String getModName(String modId);

    /**
     * Attempt to place a fluid packet from a pipe into a container, modifying the packet to contain anything that is left over afterward.
     * @param pipe The pipe inserting the fluid.
     * @param level The current level.
     * @param pipePos The position of the pipe inserting the fluid.
     * @param pipeState The block state of the pipe inserting the fluid.
     * @param containerEntity The container receiving the fluid packet.
     * @param containerPos The position of the container.
     * @param fluid The fluid being inserted.
     * @param fluidPacket The fluid packet being inserted.
     * @return True if the entire packet was inserted and can be safely deleted from the pipe.
     */
    boolean handleFluidInsertion(FluidPipeEntity pipe, ServerLevel level, BlockPos pipePos, BlockState pipeState, BlockEntity containerEntity, BlockPos containerPos, FluidWithData fluid, FluidInPipe fluidPacket);

    /**
     * @param level The current level.
     * @param containerPos The position to check for a container.
     * @param face The side of the block to check for access.
     * @return True if there is an accessible fluid container with an accessible face in the given direction.
     */
    boolean canAccessFluidContainer(Level level, BlockPos containerPos, Direction face);

    /**
     * Remove a fluid packet from a container and place it into a pipe that is extracting that fluid.
     * @param pipe The pipe extracting the fluid.
     * @param pipeState The block state of the pipe extracting the fluid.
     * @param level The current level.
     * @param containerPos The position of the adjacent container.
     * @param face The face that is being extracted from.
     * @param amount The amount the pipe is trying to extract.
     * @param predicate Conditions that the fluid being extracted must match.
     * @return True if any fluid was successfully extracted.
     */
    boolean handleFluidExtraction(FluidPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<FluidWithData> predicate);

    /**
     * Get the fluid associated with an item stack.
     * @param stack The fluid-holding item stack.
     * @return The fluid held by or associated with the item, or an empty fluid if it doesn't have one.
     */
    FluidWithData getFluidFromStack(ItemStack stack);

    /**
     * @param fluid A fluid.
     * @return The user-facing name of the fluid, as a component.
     */
    Component getFluidName(FluidWithData fluid);

    /**
     * @return Empty fluid data for this loader.
     */
    default Either<DataComponentPatch, CompoundTag> emptyFluidData() {
        return Either.left(DataComponentPatch.EMPTY);
    }

    /**
     * @param fluidModel The model of the fluid's block form.
     * @param fluid The fluid to get the tint from.
     * @param level The current level.
     * @param pos The position in the world at which the fluid is being rendered.
     * @return The tint of the given fluid.
     */
    int getFluidTint(FluidModel fluidModel, FluidWithData fluid, BlockAndTintGetter level, BlockPos pos);

}
