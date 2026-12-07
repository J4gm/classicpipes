package jagm.classicpipes.services;

import com.mojang.datafixers.util.Either;
import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.blockentity.ItemPipeEntity;
import jagm.classicpipes.client.network.ForgeClientPacketHandler;
import jagm.classicpipes.network.ForgeServerPacketHandler;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.FluidWithData;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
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
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.items.IItemHandler;
import org.apache.commons.lang3.function.TriFunction;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/** Implementation of loader-specific methods on Forge. */
public class ForgeService implements LoaderService {

    @Override
    public <B extends BlockEntity> BlockEntityType<B> createBlockEntityType(BiFunction<BlockPos, BlockState, B> blockEntitySupplier, Block... validBlocks) {
        return new BlockEntityType<>(blockEntitySupplier::apply, Set.of(validBlocks));
    }

    @Override
    public <M extends AbstractContainerMenu, D> MenuType<M> createMenuType(TriFunction<Integer, Inventory, D, M> menuSupplier, StreamCodec<RegistryFriendlyByteBuf, D> codec) {
        return IForgeMenuType.create((id, inventory, buffer) -> menuSupplier.apply(id, inventory, codec.decode(new RegistryFriendlyByteBuf(buffer, inventory.player.registryAccess()))));
    }

    @Override
    public <M extends AbstractContainerMenu> MenuType<M> createSimpleMenuType(BiFunction<Integer, Inventory, M> menuSupplier) {
        return new MenuType<>(menuSupplier::apply, FeatureFlags.DEFAULT_FLAGS);
    }

    @Override
    public <D> void openMenu(ServerPlayer player, MenuProvider menuProvider, D payload, StreamCodec<RegistryFriendlyByteBuf, D> codec) {
        player.openMenu(menuProvider, buffer -> codec.encode(new RegistryFriendlyByteBuf(buffer, player.registryAccess()), payload));
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        ForgeClientPacketHandler.sendToServer(payload);
    }

    @Override
    public void sendToClient(ServerPlayer player, CustomPacketPayload payload) {
        ForgeServerPacketHandler.sendToClient(player, payload);
    }

    @Override
    public boolean canAccessContainer(Level level, BlockPos containerPos, Direction face) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipe connections are handled elsewhere.
        if (blockEntity instanceof ItemPipeEntity) {
            return false;
        }
        if (blockEntity != null) {
            Optional<IItemHandler> itemHandlerOptional = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve();
            if (itemHandlerOptional.isPresent()) {
                return true;
            }
        }
        // Fall back on vanilla methods, because there are some vanilla containers that Forge doesn't wrap, and modded
        // containers don't get automatically wrapped.
        return MiscUtil.canAccessVanillaContainer(level, blockEntity, level.getBlockState(containerPos), containerPos, face);
    }

    @Override
    public boolean handleItemInsertion(ItemPipeEntity pipe, ServerLevel level, BlockPos pipePos, BlockState pipeState, ItemInPipe item) {
        // Get the block entity being inserted into. Could be null.
        BlockPos containerPos = pipePos.relative(item.getTargetDirection());
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // If the entity is a pipe, pass the item to it.
        if (blockEntity instanceof ItemPipeEntity nextPipe) {
            item.resetProgress(item.getTargetDirection().getOpposite());
            nextPipe.insertPipeItem(level, item);
            level.sendBlockUpdated(containerPos, nextPipe.getBlockState(), nextPipe.getBlockState(), 2);
            return true;
        }
        Direction face = item.getTargetDirection().getOpposite();
        boolean hasItemHandler = false;
        if (blockEntity != null) {
            // Find a Forge item handler for the face of the block being inserted into.
            Optional<IItemHandler> itemHandlerOptional = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve();
            if (itemHandlerOptional.isPresent()) {
                hasItemHandler = true;
                // Attempt item insertion.
                IItemHandler itemHandler = itemHandlerOptional.get();
                ItemStack stack = item.getStack();
                for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
                    stack = itemHandler.insertItem(slot, stack, false);
                    if (stack.isEmpty()) {
                        return true;
                    }
                }
                // Update the pipe item to contain any leftover items that couldn't be inserted.
                item.setStack(stack);
            }
        }
        if (!hasItemHandler) {
            // Find a vanilla container.
            Container container = MiscUtil.getVanillaContainer(level, blockEntity, level.getBlockState(containerPos), containerPos);
            if (container != null) {
                // Attempt item insertion.
                ItemStack remaining = HopperBlockEntity.addItem(null, container, item.getStack(), face);
                if (remaining.isEmpty()) {
                    return true;
                }
                // Update the pipe item to contain any leftover items that couldn't be inserted.
                item.setStack(remaining);
            }
        }
        // Part of the item was not inserted, so bounce it back into the pipe.
        item.resetProgress(item.getTargetDirection());
        pipe.routeItem(pipeState, item);
        return false;
    }

    @Override
    public boolean handleItemExtraction(ItemPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<ItemStack> predicate) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipes cannot extract from other pipes.
        if (blockEntity instanceof ItemPipeEntity) {
            return false;
        }
        boolean hasItemHandler = false;
        if (blockEntity != null) {
            // Get the Forge item handler for the face of the block being extracted from.
            Optional<IItemHandler> itemHandlerOptional = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve();
            if (itemHandlerOptional.isPresent()) {
                hasItemHandler = true;
                IItemHandler itemHandler = itemHandlerOptional.get();
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int slot = itemHandler.getSlots() - 1; slot >= 0; slot--) {
                    // Check that this item matches the predicate.
                    if (predicate.test(itemHandler.getStackInSlot(slot))) {
                        // Extract the item.
                        ItemStack stack = itemHandler.extractItem(slot, amount, false);
                        if (!stack.isEmpty()) {
                            // Insert the extracted item into the pipe.
                            pipe.setItem(face.getOpposite(), stack);
                            // Only one item stack should be extracted at a time.
                            return true;
                        }
                    }
                }
            }
        }
        if (!hasItemHandler) {
            // Fall back on the vanilla container.
            Container container = MiscUtil.getVanillaContainer(level, blockEntity, level.getBlockState(containerPos), containerPos);
            if (container != null) {
                int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int i = slots.length - 1; i >= 0; i--) {
                    int slot = slots[i];
                    ItemStack slotStack = container.getItem(slot);
                    int amountToTake = Math.min(slotStack.getCount(), amount);
                    // Get the stack that will be extracted.
                    ItemStack extracted = slotStack.copyWithCount(amountToTake);
                    // Check that this item matches the predicate.
                    if (predicate.test(slotStack) && !extracted.isEmpty() && MiscUtil.canTakeItemFromVanillaContainer(container, slot, extracted, face)) {
                        // Remove the extracted stack from the container.
                        container.removeItem(slot, amountToTake);
                        container.setChanged();
                        // Insert the extracted stack into the pipe.
                        pipe.setItem(face.getOpposite(), slotStack.copyWithCount(amountToTake));
                        // Only one item stack should be extracted at a time.
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public List<ItemStack> getExtractableContainerItems(ServerLevel level, BlockPos pos, Direction face) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        List<ItemStack> stacks = new ArrayList<>();
        if (blockEntity != null) {
            // Get the Forge item handler.
            Optional<IItemHandler> itemHandlerOptional = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve();
            if (itemHandlerOptional.isPresent()) {
                IItemHandler itemHandler = itemHandlerOptional.get();
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int slot = itemHandler.getSlots() - 1; slot >= 0; slot--) {
                    ItemStack slotStack = itemHandler.getStackInSlot(slot);
                    // Simulate the extraction to get the amount that could be extracted.
                    ItemStack extractable = itemHandler.extractItem(slot, slotStack.getCount(), true);
                    // Handle the edge case of over-sized stacks (e.g. Sophisticated Storage chests).
                    // Assume that the whole stack can be extracted as long as an amount up to the item's stack size can be.
                    if (extractable.getCount() >= slotStack.getMaxStackSize()) {
                        extractable.setCount(slotStack.getCount());
                    }
                    MiscUtil.mergeStackIntoList(stacks, extractable);
                }
                return stacks;
            }
        }
        // Fall back on the vanilla container.
        Container container = MiscUtil.getVanillaContainer(level, level.getBlockState(pos), pos);
        if (container != null) {
            // Get the accessible slots. For non-worldly containers, this is all slots.
            int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
            // Pipes should extract from bottom to top because it keeps stacks neater.
            for (int i = slots.length - 1; i >= 0; i--) {
                int slot = slots[i];
                ItemStack extractable = container.getItem(slot);
                // Test if the item in the slot can be extracted.
                if (MiscUtil.canTakeItemFromVanillaContainer(container, slot, extractable, face)) {
                    MiscUtil.mergeStackIntoList(stacks, extractable);
                }
            }
        }
        return stacks;
    }

    @Override
    public List<ItemStack> getAllContainerItems(ServerLevel level, BlockPos pos, Direction face) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        List<ItemStack> stacks = new ArrayList<>();
        if (blockEntity != null) {
            // Get the Forge item handler for the container.
            Optional<IItemHandler> itemHandlerOptional = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve();
            if (itemHandlerOptional.isPresent()) {
                IItemHandler itemHandler = itemHandlerOptional.get();
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int slot = itemHandler.getSlots() - 1; slot >= 0; slot--) {
                    MiscUtil.mergeStackIntoList(stacks, itemHandler.getStackInSlot(slot));
                }
                return stacks;
            }
        }
        // Fall back on the vanilla container.
        Container container = MiscUtil.getVanillaContainer(level, level.getBlockState(pos), pos);
        if (container != null) {
            // Get the accessible slots.
            int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
            // Pipes should extract from bottom to top because it keeps stacks neater.
            for (int i = slots.length - 1; i >= 0; i--) {
                MiscUtil.mergeStackIntoList(stacks, container.getItem(slots[i]));
            }
        }
        return stacks;
    }

    @Override
    public boolean extractSpecificItem(ItemPipeEntity pipe, ServerLevel level, BlockPos containerPos, Direction face, ItemStack stack) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Copy the stack for modification.
        ItemStack target = stack.copy();
        boolean hasItemHandler = false;
        if (blockEntity != null) {
            // Get the Forge item handler for this container.
            Optional<IItemHandler> itemHandlerOptional = blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve();
            if (itemHandlerOptional.isPresent()) {
                hasItemHandler = true;
                IItemHandler itemHandler = itemHandlerOptional.get();
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int slot = itemHandler.getSlots() - 1; slot >= 0; slot--) {
                    if (ItemStack.isSameItemSameComponents(stack, itemHandler.getStackInSlot(slot))) {
                        // While loop for situations where the stack in a slot is oversized.
                        while (!itemHandler.getStackInSlot(slot).isEmpty()) {
                            // Attempt item extraction.
                            ItemStack extracted = itemHandler.extractItem(slot, target.getCount(), false);
                            if (!extracted.isEmpty()) {
                                target.shrink(extracted.getCount());
                                // Insert the extracted stack into the pipe.
                                pipe.setItem(face.getOpposite(), extracted);
                                if (target.isEmpty()) {
                                    return true;
                                }
                            } else {
                                // Break from the while loop if nothing was extracted, even if there are still items in the slot.
                                break;
                            }
                        }
                    }
                }
            }
        }
        if (!hasItemHandler) {
            // Fall back on the vanilla container.
            Container container = MiscUtil.getVanillaContainer(level, level.getBlockState(containerPos), containerPos);
            if (container != null) {
                // Get the accessible slots.
                int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int i = slots.length - 1; i >= 0; i--) {
                    int slot = slots[i];
                    ItemStack slotStack = container.getItem(slot);
                    if (ItemStack.isSameItemSameComponents(target, slotStack)) {
                        // Get the stack that could be removed from this slot.
                        int amountToTake = Math.min(slotStack.getCount(), target.getCount());
                        ItemStack extracted = slotStack.copyWithCount(amountToTake);
                        // Test if the stack can be extracted.
                        if (!extracted.isEmpty() && MiscUtil.canTakeItemFromVanillaContainer(container, slot, extracted, face)) {
                            // Remove the stack from the container.
                            container.removeItem(slot, amountToTake);
                            container.setChanged();
                            target.shrink(amountToTake);
                            // Insert the extracted stack into the pipe.
                            pipe.setItem(face.getOpposite(), extracted);
                            if (target.isEmpty()) {
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    @Override
    public String getModName(String modId) {
        return ModList.getModContainerById(modId).map(ModContainer::getModInfo).map(IModInfo::getDisplayName).orElse(modId);
    }

    @Override
    public boolean handleFluidInsertion(FluidPipeEntity pipe, ServerLevel level, BlockPos pipePos, BlockState pipeState, BlockEntity containerEntity, BlockPos containerPos, FluidWithData fluid, FluidInPipe fluidPacket) {
        // Unlike with item pipes there's no need to handle passing into pipes; that is done in the entity's tick method.
        Direction face = fluidPacket.getTargetDirection().getOpposite();
        // Get the fluid handler being inserted into.
        Optional<IFluidHandler> fluidHandlerOptional = containerEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, face).resolve();
        if (fluidHandlerOptional.isPresent()) {
            IFluidHandler fluidHandler = fluidHandlerOptional.get();
            // Create a Forge fluid stack from the Classic Pipes fluid data.
            FluidStack fluidStack = new FluidStack(fluid.getFluid(), fluidPacket.getAmount(), fluid.getCompoundTag());
            // Attempt to insert the fluid stack into the handler.
            int amountFilled = fluidHandler.fill(fluidStack, IFluidHandler.FluidAction.EXECUTE);
            if (amountFilled >= fluidPacket.getAmount()) {
                return true;
            }
            // Reduce fluid packet size by the amount that was successfully inserted.
            fluidPacket.setAmount(fluidPacket.getAmount() - amountFilled);
        }
        return false;
    }

    @Override
    public boolean canAccessFluidContainer(Level level, BlockPos containerPos, Direction face) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipe connections are handled elsewhere.
        if (blockEntity instanceof FluidPipeEntity) {
            return false;
        } else if (blockEntity != null) {
            // Test if there is a fluid handler present.
            return blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, face).resolve().isPresent();
        }
        return false;
    }

    @Override
    public boolean handleFluidExtraction(FluidPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<FluidWithData> predicate) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipes cannot extract from other pipes, and fluid pipes can't extract anything if they are already full.
        if (blockEntity instanceof FluidPipeEntity || pipe.totalAmount() >= FluidPipeEntity.CAPACITY) {
            return false;
        } else if (blockEntity != null) {
            // Get the fluid handler.
            Optional<IFluidHandler> fluidHandlerOptional = blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, face).resolve();
            if (fluidHandlerOptional.isPresent()) {
                IFluidHandler fluidHandler = fluidHandlerOptional.get();
                // Get the maximum amount that the pipe can extract.
                int amountToDrain = Math.min(amount, pipe.remainingCapacity());
                if (amountToDrain > 0) {
                    // Get the fluid stack that should be extracted; let the fluid handler provide a new fluid if the pipe is empty.
                    FluidStack fluidStack = pipe.isEmpty() ?
                            fluidHandler.drain(amountToDrain, IFluidHandler.FluidAction.SIMULATE) :
                            new FluidStack(pipe.getFluid().getFluid(), amountToDrain, pipe.getFluid().getCompoundTag());
                    FluidWithData fluid = new FluidWithData(fluidStack.getFluid(), fluidStack.getTag());
                    // Attempt to extract the fluid, as long as it matches the predicate.
                    // TODO alternate tanks are inaccessible if the first tank's fluid doesn't match the predicate. Not sure if there's a way around this in Forge. Needs investigation.
                    if (predicate.test(fluid) && !fluidStack.isEmpty()) {
                        // Extract the fluid.
                        FluidStack drainedStack = fluidHandler.drain(fluidStack, IFluidHandler.FluidAction.EXECUTE);
                        if (!drainedStack.isEmpty()) {
                            // Insert the extracted fluid into the pipe.
                            pipe.setFluid(fluid);
                            pipe.insertFluidPacket(level, new FluidInPipe(drainedStack.getAmount(), pipe.getTargetSpeed(), (short) 0, face.getOpposite(), face.getOpposite(), (short) 0));
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    @Override
    public FluidWithData getFluidFromStack(ItemStack stack) {
        // Get the item's fluid handler if it has one.
        Optional<IFluidHandler> fluidHandlerOptional = stack.getCapability(ForgeCapabilities.FLUID_HANDLER).resolve();
        if (stack.has(ClassicPipes.FLUID_DATA_COMPONENT)) {
            // Return the fluid from the Classic Pipes component, if present. e.g. from a fluid filter item.
            return stack.get(ClassicPipes.FLUID_DATA_COMPONENT);
        } else if (fluidHandlerOptional.isPresent()) {
            // Return the fluid in the first tank of the handler, if present.
            FluidStack fluidInItem = fluidHandlerOptional.get().getFluidInTank(0);
            return new FluidWithData(fluidInItem.getFluid(), fluidInItem.getTag());
        } else if (stack.getItem() instanceof BucketItem bucket) {
            // Return the fluid associated with a vanilla-style bucket item.
            return new FluidWithData(bucket.getFluid(), this.emptyFluidData());
        }
        // Return an empty fluid by default.
        return new FluidWithData(Fluids.EMPTY, this.emptyFluidData());
    }

    @Override
    public Component getFluidName(FluidWithData fluid) {
        return fluid.getFluid().getFluidType().getDescription(new FluidStack(fluid.getFluid(), 1, fluid.getCompoundTag()));
    }

    @Override
    public int getFluidTint(FluidModel fluidModel, FluidWithData fluid, BlockAndTintGetter level, BlockPos pos) {
        return IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(new FluidStack(fluid.getFluid(), 1, fluid.getCompoundTag()));
    }

    @Override
    public Either<DataComponentPatch, CompoundTag> emptyFluidData() {
        return Either.right(new CompoundTag());
    }

}
