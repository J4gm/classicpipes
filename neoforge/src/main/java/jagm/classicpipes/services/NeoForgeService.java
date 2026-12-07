package jagm.classicpipes.services;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.blockentity.ItemPipeEntity;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.FluidWithData;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforgespi.language.IModInfo;
import org.apache.commons.lang3.function.TriFunction;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/** Implementation of loader-specific methods on NeoForge. */
public class NeoForgeService implements LoaderService {

    @Override
    public <B extends BlockEntity> BlockEntityType<B> createBlockEntityType(BiFunction<BlockPos, BlockState, B> blockEntitySupplier, Block... validBlocks) {
        return new BlockEntityType<>(blockEntitySupplier::apply, Set.of(validBlocks));
    }

    @Override
    public <M extends AbstractContainerMenu, D> MenuType<M> createMenuType(TriFunction<Integer, Inventory, D, M> menuSupplier, StreamCodec<RegistryFriendlyByteBuf, D> codec) {
        return IMenuTypeExtension.create((id, inventory, buffer) -> menuSupplier.apply(id, inventory, codec.decode(buffer)));
    }

    @Override
    public <M extends AbstractContainerMenu> MenuType<M> createSimpleMenuType(BiFunction<Integer, Inventory, M> menuSupplier) {
        return new MenuType<>(menuSupplier::apply, FeatureFlags.DEFAULT_FLAGS);
    }

    @Override
    public <D> void openMenu(ServerPlayer player, MenuProvider menuProvider, D payload, StreamCodec<RegistryFriendlyByteBuf, D> codec) {
        player.openMenu(menuProvider, buffer -> codec.encode(buffer, payload));
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }

    @Override
    public void sendToClient(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    @Override
    public boolean canAccessContainer(Level level, BlockPos containerPos, Direction face) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipe connections are handled elsewhere.
        if (blockEntity instanceof ItemPipeEntity) {
            return false;
        }
        BlockState state = level.getBlockState(containerPos);
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, containerPos, state, blockEntity, face);
        if (itemHandler != null) {
            return true;
        } else {
            // Fall back on vanilla behaviour.
            return MiscUtil.canAccessVanillaContainer(level, blockEntity, state, containerPos, face);
        }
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
        // Get the item handler for the face of the block being inserted into.
        Direction face = item.getTargetDirection().getOpposite();
        BlockState state = level.getBlockState(containerPos);
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, containerPos, state, blockEntity, face);
        // Attempt to insert the item into the handler.
        if (itemHandler != null) {
            ItemStack stack = item.getStack();
            try (Transaction transaction = Transaction.open(null)) {
                for (int slot = 0; slot < itemHandler.size(); slot++) {
                    stack.shrink(itemHandler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction));
                    if (stack.isEmpty()) {
                        transaction.commit();
                        return true;
                    }
                }
                transaction.commit();
            }
            // Update the item to contain leftover stacks that couldn't be inserted.
            item.setStack(stack);
        } else {
            // Fall back on vanilla container behaviour.
            Container container = MiscUtil.getVanillaContainer(level, blockEntity, level.getBlockState(containerPos), containerPos);
            if (container != null) {
                ItemStack remaining = HopperBlockEntity.addItem(null, container, item.getStack(), face);
                if (remaining.isEmpty()) {
                    return true;
                }
                item.setStack(remaining);
            }
        }
        // If the item was not fully inserted, bounce it back into the pipe.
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
        BlockState state = level.getBlockState(containerPos);
        // Get the item handler.
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, containerPos, state, blockEntity, face);
        // Attempt item extraction.
        if (itemHandler != null) {
            try (Transaction transaction = Transaction.open(null)) {
                // Pipes should extract from bottom to top because it keeps stacks neater.
                for (int slot = itemHandler.size() - 1; slot >= 0; slot--) {
                    // Save the resource, because the slot's resource will be blanked if it is all extracted.
                    ItemResource itemResource = itemHandler.getResource(slot);
                    if (!itemResource.isEmpty()) {
                        int amountToExtract = Math.min(amount, itemResource.getMaxStackSize());
                        // Check that this item matches the predicate.
                        if (predicate.test(itemResource.toStack(amountToExtract))) {
                            // Extract the item.
                            ItemStack extracted = itemResource.toStack(itemHandler.extract(slot, itemResource, amountToExtract, transaction));
                            if (!extracted.isEmpty()) {
                                // Insert the extracted item into the pipe.
                                pipe.setItem(face.getOpposite(), extracted);
                                transaction.commit();
                                // Only one item should be extracted at a time.
                                return true;
                            }
                        }
                    }
                }
            }
        } else {
            // Fall back to vanilla behaviour.
            Container container = MiscUtil.getVanillaContainer(level, blockEntity, level.getBlockState(containerPos), containerPos);
            if (container != null) {
                int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
                for (int i = slots.length - 1; i >= 0; i--) {
                    int slot = slots[i];
                    ItemStack slotStack = container.getItem(slot);
                    int amountToTake = Math.min(slotStack.getCount(), amount);
                    ItemStack extracted = slotStack.copyWithCount(amountToTake);
                    if (predicate.test(slotStack) && !extracted.isEmpty() && MiscUtil.canTakeItemFromVanillaContainer(container, slot, extracted, face)) {
                        container.removeItem(slot, amountToTake);
                        container.setChanged();
                        pipe.setItem(face.getOpposite(), slotStack.copyWithCount(amountToTake));
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean extractSpecificItem(ItemPipeEntity pipe, ServerLevel level, BlockPos containerPos, Direction face, ItemStack stack) {
        // Copy the stack so it can be safely modified.
        ItemStack target = stack.copy();
        // Get the container's item handler.
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, containerPos, face);
        if (itemHandler != null) {
            try (Transaction transaction = Transaction.open(null)) {
                // Extract from bottom to top to keep stacks neater.
                for (int slot = itemHandler.size() - 1; slot >= 0; slot--) {
                    ItemResource itemResource = itemHandler.getResource(slot);
                    if (!itemResource.isEmpty() && itemResource.matches(target)) {
                        // Loop to respect stack size limits if the slot is oversized.
                        while (itemHandler.getAmountAsInt(slot) > 0) {
                            // Extract the item.
                            ItemStack extracted = itemResource.toStack(itemHandler.extract(slot, itemResource, target.getCount(), transaction));
                            if (!extracted.isEmpty()) {
                                target.shrink(extracted.getCount());
                                pipe.setItem(face.getOpposite(), extracted);
                                if (target.isEmpty()) {
                                    transaction.commit();
                                    return true;
                                }
                            } else {
                                break;
                            }
                        }
                    }
                }
            }
        } else {
            // Fall back on vanilla behaviour.
            Container container = MiscUtil.getVanillaContainer(level, level.getBlockState(containerPos), containerPos);
            if (container != null) {
                int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
                for (int i = slots.length - 1; i >= 0; i--) {
                    int slot = slots[i];
                    ItemStack slotStack = container.getItem(slot);
                    if (ItemStack.isSameItemSameComponents(target, slotStack)) {
                        int amountToTake = Math.min(slotStack.getCount(), target.getCount());
                        ItemStack extracted = slotStack.copyWithCount(amountToTake);
                        if (!extracted.isEmpty() && MiscUtil.canTakeItemFromVanillaContainer(container, slot, extracted, face)) {
                            container.removeItem(slot, amountToTake);
                            container.setChanged();
                            target.shrink(amountToTake);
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
    public List<ItemStack> getExtractableContainerItems(ServerLevel level, BlockPos pos, Direction face) {
        // Get the container's item handler.
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, pos, face);
        List<ItemStack> stacks = new ArrayList<>();
        if (itemHandler != null) {
            // Open a transaction without committing it to test which items can be extracted.
            try (Transaction transaction = Transaction.open(null)) {
                // Pipes should extract from bottom to top to keep stacks neater.
                for (int slot = itemHandler.size() - 1; slot >= 0; slot--) {
                    ItemResource itemResource = itemHandler.getResource(slot);
                    if (!itemResource.isEmpty()) {
                        int prevAmount = itemHandler.getAmountAsInt(slot);
                        int extractable = itemHandler.extract(slot, itemResource, prevAmount, transaction);
                        // Handle the edge case of over-sized stacks (e.g. Sophisticated Storage chests).
                        // Assume that the whole stack can be extracted as long as an amount up to the item's stack size can be.
                        if (extractable >= itemResource.getMaxStackSize()) {
                            extractable = prevAmount;
                        }
                        MiscUtil.mergeStackIntoList(stacks, itemResource.toStack(extractable));
                    }
                }
            }
        } else {
            // Fall back on vanilla behaviour.
            Container container = MiscUtil.getVanillaContainer(level, level.getBlockState(pos), pos);
            if (container != null) {
                int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
                for (int i = slots.length - 1; i >= 0; i--) {
                    int slot = slots[i];
                    ItemStack extractable = container.getItem(slot);
                    if (MiscUtil.canTakeItemFromVanillaContainer(container, slot, extractable, face)) {
                        MiscUtil.mergeStackIntoList(stacks, extractable);
                    }
                }
            }
        }
        return stacks;
    }

    @Override
    public List<ItemStack> getAllContainerItems(ServerLevel level, BlockPos pos, Direction face) {
        // Get the container's item handler.
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, pos, face);
        List<ItemStack> stacks = new ArrayList<>();
        if (itemHandler != null) {
            // Grab all the items in the container.
            for (int slot = itemHandler.size() - 1; slot >= 0; slot--) {
                MiscUtil.mergeStackIntoList(stacks, itemHandler.getResource(slot).toStack(itemHandler.getAmountAsInt(slot)));
            }
        } else {
            // Fall back on vanilla behaviour.
            Container container = MiscUtil.getVanillaContainer(level, level.getBlockState(pos), pos);
            if (container != null) {
                int[] slots = container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray();
                for (int i = slots.length - 1; i >= 0; i--) {
                    MiscUtil.mergeStackIntoList(stacks, container.getItem(slots[i]));
                }
            }
        }
        return stacks;
    }

    @Override
    public String getModName(String modId) {
        return ModList.get().getModContainerById(modId).map(ModContainer::getModInfo).map(IModInfo::getDisplayName).orElse(modId);
    }

    @Override
    public boolean handleFluidInsertion(FluidPipeEntity pipe, ServerLevel level, BlockPos pipePos, BlockState pipeState, BlockEntity containerEntity, BlockPos containerPos, FluidWithData fluid, FluidInPipe fluidPacket) {
        // Unlike with item pipes there's no need to handle passing into pipes; that is done in the entity's tick method.
        Direction face = fluidPacket.getTargetDirection().getOpposite();
        BlockState state = level.getBlockState(containerPos);
        // Get the fluid handler being inserted into.
        ResourceHandler<FluidResource> fluidHandler = level.getCapability(Capabilities.Fluid.BLOCK, containerPos, state, containerEntity, face);
        // Attempt to insert the fluid packet into the handler.
        if (fluidHandler != null) {
            try (Transaction transaction = Transaction.open(null)) {
                // Create a NeoForge fluid resource from the Classic Pipes fluid data.
                FluidResource fluidResource = FluidResource.of(fluid.getFluid(), fluid.getComponents());
                if (!fluidResource.isEmpty()) {
                    int amountFilled = fluidHandler.insert(fluidResource, fluidPacket.getAmount(), transaction);
                    transaction.commit();
                    if (amountFilled >= fluidPacket.getAmount()) {
                        return true;
                    }
                    // Reduce fluid packet size by the amount that was successfully inserted.
                    fluidPacket.setAmount(fluidPacket.getAmount() - amountFilled);
                }
            }
        }
        return false;
    }

    @Override
    public boolean canAccessFluidContainer(Level level, BlockPos containerPos, Direction face) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipe connections are handled elsewhere.
        if (blockEntity instanceof FluidPipeEntity) {
            return false;
        }
        return level.getCapability(Capabilities.Fluid.BLOCK, containerPos, level.getBlockState(containerPos), blockEntity, face) != null;
    }

    @Override
    public boolean handleFluidExtraction(FluidPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<FluidWithData> predicate) {
        BlockEntity blockEntity = level.getBlockEntity(containerPos);
        // Pipes cannot extract from other pipes, and fluid pipes can't extract anything if they are already full.
        if (blockEntity instanceof FluidPipeEntity || pipe.totalAmount() >= FluidPipeEntity.CAPACITY) {
            return false;
        }
        BlockState state = level.getBlockState(containerPos);
        // Get the fluid handler.
        ResourceHandler<FluidResource> fluidHandler = level.getCapability(Capabilities.Fluid.BLOCK, containerPos, state, blockEntity, face);
        // Attempt fluid extraction.
        if (fluidHandler != null) {
            // Get the maximum amount that the pipe can extract.
            int amountToDrain = Math.min(amount, pipe.remainingCapacity());
            if (amountToDrain > 0) {
                if (pipe.isEmpty()) {
                    // If the pipe has no existing fluid, extract the first available fluid.
                    for (int tank = 0; tank < fluidHandler.size(); tank++) {
                        FluidResource tankResource = fluidHandler.getResource(tank);
                        if (!tankResource.isEmpty() && predicate.test(new FluidWithData(tankResource.getFluid(), tankResource.getComponentsPatch()))) {
                            if (this.tryExtractFluid(fluidHandler, tankResource, amountToDrain, pipe, level, face)) {
                                return true;
                            }
                        }
                    }
                } else {
                    // Otherwise extract a fluid matching the fluid already in the pipe.
                    FluidResource fluidResource = FluidResource.of(pipe.getFluid().getFluid(), pipe.getFluid().getComponents());
                    if (predicate.test(pipe.getFluid()) && !fluidResource.isEmpty()) {
                        return this.tryExtractFluid(fluidHandler, fluidResource, amountToDrain, pipe, level, face);
                    }
                }
            }
        }
        return false;
    }

    private boolean tryExtractFluid(ResourceHandler<FluidResource> fluidHandler, FluidResource fluidResource, int amountToDrain, FluidPipeEntity pipe, ServerLevel level, Direction face) {
        try (Transaction transaction = Transaction.open(null)) {
            int amountExtracted = fluidHandler.extract(fluidResource, amountToDrain, transaction);
            if (amountExtracted > 0) {
                // Insert the extracted fluid into the pipe.
                pipe.setFluid(new FluidWithData(fluidResource.getFluid(), fluidResource.getComponentsPatch()));
                pipe.insertFluidPacket(level, new FluidInPipe(amountExtracted, pipe.getTargetSpeed(), (short) 0, face.getOpposite(), face.getOpposite(), (short) 0));
                transaction.commit();
                return true;
            }
        }
        return false;
    }

    @Override
    public FluidWithData getFluidFromStack(ItemStack stack) {
        // Get the item's fluid handler if it has one.
        ResourceHandler<FluidResource> fluidHandler = ItemAccess.forStack(stack).getCapability(Capabilities.Fluid.ITEM);
        if (stack.has(ClassicPipes.FLUID_DATA_COMPONENT)) {
            // Return the fluid from the Classic Pipes component, if present. e.g. from a fluid filter item.
            return stack.get(ClassicPipes.FLUID_DATA_COMPONENT);
        } else if (fluidHandler != null) {
            // Return the fluid in the first tank of the handler, if present.
            FluidResource fluidResource = fluidHandler.getResource(0);
            return new FluidWithData(fluidResource.getFluid(), fluidResource.getComponentsPatch());
        } else if (stack.getItem() instanceof BucketItem bucket) {
            // Return the fluid associated with a vanilla-style bucket item.
            return new FluidWithData(bucket.content, this.emptyFluidData());
        }
        // Return an empty fluid by default.
        return new FluidWithData(Fluids.EMPTY, this.emptyFluidData());
    }

    @Override
    public Component getFluidName(FluidWithData fluid) {
        return fluid.getFluid().getFluidType().getDescription(new FluidStack(fluid.getFluid().builtInRegistryHolder(), 1, fluid.getComponents()));
    }

    @Override
    public int getFluidTint(FluidModel fluidModel, FluidWithData fluid, BlockAndTintGetter level, BlockPos pos) {
        if (fluidModel.fluidTintSource() != null) {
            return fluidModel.fluidTintSource().colorAsStack(new FluidStack(fluid.getFluid(), 1, fluid.getComponents()));
        } else {
            return -1;
        }
    }

}
