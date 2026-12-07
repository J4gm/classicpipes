package jagm.classicpipes.services;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.FabricEntrypoint;
import jagm.classicpipes.block.FluidPipeBlock;
import jagm.classicpipes.block.PipeBlock;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.blockentity.ItemPipeEntity;
import jagm.classicpipes.util.FluidInPipe;
import jagm.classicpipes.util.FluidWithData;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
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
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.apache.commons.lang3.function.TriFunction;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Implementation of loader-specific methods on Fabric. */
public class FabricService implements LoaderService {

    @Override
    public <B extends BlockEntity> BlockEntityType<B> createBlockEntityType(BiFunction<BlockPos, BlockState, B> blockEntitySupplier, Block... validBlocks) {
        return FabricBlockEntityTypeBuilder.create(blockEntitySupplier::apply, validBlocks).build();
    }

    @Override
    public <M extends AbstractContainerMenu, D> MenuType<M> createMenuType(TriFunction<Integer, Inventory, D, M> menuSupplier, StreamCodec<RegistryFriendlyByteBuf, D> codec) {
        return new ExtendedMenuType<>(menuSupplier::apply, codec);
    }

    @Override
    public <M extends AbstractContainerMenu> MenuType<M> createSimpleMenuType(BiFunction<Integer, Inventory, M> menuSupplier) {
        return new MenuType<>(menuSupplier::apply, FeatureFlags.DEFAULT_FLAGS);
    }

    @Override
    public <D> void openMenu(ServerPlayer player, MenuProvider menuProvider, D payload, StreamCodec<RegistryFriendlyByteBuf, D> codec) {
        player.openMenu(new ExtendedMenuProvider<D>() {

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                return menuProvider.createMenu(id, inventory, player);
            }

            @Override
            public Component getDisplayName() {
                return menuProvider.getDisplayName();
            }

            @Override
            public D getScreenOpeningData(ServerPlayer serverPlayer) {
                return payload;
            }

        });
    }

    @Override
    public boolean canAccessContainer(Level level, BlockPos containerPos, Direction face) {
        BlockState state = level.getBlockState(containerPos);
        // Pipe connections are handled elsewhere.
        if (state.getBlock() instanceof PipeBlock) {
            return false;
        }
        Storage<ItemVariant> itemHandler = ItemStorage.SIDED.find(level, containerPos, face);
        if (itemHandler != null) {
            return itemHandler.supportsInsertion() || itemHandler.supportsExtraction();
        }
        // Fabric automatically wraps most modded and vanilla containers, so vanilla fallback should be unnecessary.
        return false;
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        ClientPlayNetworking.send(payload);
    }

    @Override
    public void sendToClient(ServerPlayer player, CustomPacketPayload payload) {
        ServerPlayNetworking.send(player, payload);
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
        Storage<ItemVariant> itemHandler = ItemStorage.SIDED.find(level, containerPos, face);
        // Attempt to insert the item into the handler.
        if (itemHandler != null) {
            int count = item.getStack().getCount();
            int inserted;
            try (Transaction transaction = Transaction.openOuter()) {
                inserted = (int) itemHandler.insert(ItemVariant.of(item.getStack()), count, transaction);
                transaction.commit();
            }
            if (inserted >= count) {
                return true;
            }
            // Update the pipe item to contain any leftover items that couldn't be inserted.
            item.setStack(item.getStack().copyWithCount(count - inserted));
        }
        // Part of the item was not inserted, so bounce it back into the pipe.
        item.resetProgress(item.getTargetDirection());
        pipe.routeItem(pipeState, item);
        return false;
    }

    @Override
    public boolean handleItemExtraction(ItemPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<ItemStack> predicate) {
        BlockState state = level.getBlockState(containerPos);
        // Pipes cannot extract from other pipes.
        if (state.getBlock() instanceof PipeBlock) {
            return false;
        }
        // Get the item handler for the face of the block being extracted from.
        Storage<ItemVariant> itemHandler = ItemStorage.SIDED.find(level, containerPos, face);
        // Attempt item extraction.
        if (itemHandler != null) {
            // Save the items in the handler to a list so their order can be easily reversed.
            List<StorageView<ItemVariant>> itemViewList = new ArrayList<>();
            itemHandler.nonEmptyIterator().forEachRemaining(itemViewList::add);
            // Open a transaction.
            ItemStack stack = ItemStack.EMPTY;
            try (Transaction transaction = Transaction.openOuter()) {
                // Pipes should extract from bottom to top because it keeps stacks neater, hence reverse order.
                for (int i = itemViewList.size() - 1; i >= 0; i--) {
                    StorageView<ItemVariant> itemView = itemViewList.get(i);
                    // Save the resource, because the item view's resource will change to blank once the whole stack is extracted.
                    ItemVariant resource = itemView.getResource();
                    // Check that this item matches the predicate.
                    if (predicate.test(resource.toStack())) {
                        // Extract the item.
                        int extracted = (int) itemView.extract(resource, amount, transaction);
                        if (extracted > 0) {
                            stack = resource.toStack(extracted);
                            transaction.commit();
                            // Only one item stack should be extracted at a time.
                            break;
                        }
                    }
                }
            }
            if (!stack.isEmpty()) {
                // Insert the extracted item into the pipe.
                pipe.setItem(face.getOpposite(), stack);
                return true;
            }
        }
        return false;
    }

    @Override
    public List<ItemStack> getExtractableContainerItems(ServerLevel level, BlockPos pos, Direction face) {
        // Get the container's item handler.
        Storage<ItemVariant> itemHandler = ItemStorage.SIDED.find(level, pos, face);
        List<ItemStack> stacks = new ArrayList<>();
        if (itemHandler != null) {
            // Save the items in the handler to a list so their order can be easily reversed.
            List<StorageView<ItemVariant>> itemViewList = new ArrayList<>();
            itemHandler.nonEmptyIterator().forEachRemaining(itemViewList::add);
            // Open a transaction to test which items can be extracted.
            try (Transaction transaction = Transaction.openOuter()) {
                // Pipes should extract from bottom to top because it keeps stacks neater, hence reverse order.
                for (int i = itemViewList.size() - 1; i >= 0; i--) {
                    StorageView<ItemVariant> itemView = itemViewList.get(i);
                    // Save the item variant because it will become a blank resource once the stack is empty.
                    ItemVariant itemVariant = itemView.getResource();
                    long prevAmount = itemView.getAmount();
                    // Get the amount that can be extracted.
                    long extracted = itemView.extract(itemView.getResource(), itemView.getAmount(), transaction);
                    // Handle the edge case of over-sized stacks (e.g. Sophisticated Storage chests).
                    // Assume that the whole stack can be extracted as long as an amount up to the item's stack size can be.
                    if (extracted >= itemVariant.getItem().getDefaultMaxStackSize()) {
                        extracted = prevAmount;
                    }
                    MiscUtil.mergeStackIntoList(stacks, itemVariant.toStack((int) extracted));
                }
                // Cancel the transaction to reset everything.
                transaction.abort();
            }
        }
        return stacks;
    }

    @Override
    public List<ItemStack> getAllContainerItems(ServerLevel level, BlockPos pos, Direction face) {
        // Get the container's item handler.
        Storage<ItemVariant> itemHandler = ItemStorage.SIDED.find(level, pos, face);
        List<ItemStack> stacks = new ArrayList<>();
        if (itemHandler != null) {
            // Grab all the stacks in the container.
            Iterator<StorageView<ItemVariant>> iterator = itemHandler.nonEmptyIterator();
            while (iterator.hasNext()) {
                StorageView<ItemVariant> itemView = iterator.next();
                MiscUtil.mergeStackIntoList(stacks, itemView.getResource().toStack((int) itemView.getAmount()));
            }
        }
        return stacks;
    }

    @Override
    public boolean extractSpecificItem(ItemPipeEntity pipe, ServerLevel level, BlockPos containerPos, Direction face, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // Get the container's item handler.
        Storage<ItemVariant> itemHandler = ItemStorage.SIDED.find(level, containerPos, face);
        boolean success = false;
        if (itemHandler != null) {
            // Open a transaction.
            try (Transaction transaction = Transaction.openOuter()) {
                // Get the amount that can be extracted.
                int extracted = (int) itemHandler.extract(ItemVariant.of(stack), stack.getCount(), transaction);
                if (extracted == stack.getCount()) {
                    // The total amount was successfully extracted.
                    success = true;
                    transaction.commit();
                    // Respect stack size limits rather than putting everything into the pipe in a single stack.
                    int itemsLeft = extracted;
                    while (itemsLeft > 0) {
                        int removed = Math.min(stack.getMaxStackSize(), itemsLeft);
                        // Insert each extracted stack into the pipe.
                        pipe.setItem(face.getOpposite(), stack.copyWithCount(removed));
                        itemsLeft -= removed;
                    }
                } else {
                    // If the total amount can't be extracted, cancel the transaction to reset everything.
                    transaction.abort();
                }
            }
        }
        return success;
    }

    @Override
    public String getModName(String modId) {
        return FabricLoader.getInstance().getModContainer(modId).map(ModContainer::getMetadata).map(ModMetadata::getName).orElse(modId);
    }

    @Override
    public boolean handleFluidInsertion(FluidPipeEntity pipe, ServerLevel level, BlockPos pipePos, BlockState pipeState, BlockEntity containerEntity, BlockPos containerPos, FluidWithData fluid, FluidInPipe fluidPacket) {
        // Unlike with item pipes there's no need to handle passing into pipes; that is done in the entity's tick method.
        Direction face = fluidPacket.getTargetDirection().getOpposite();
        // Get the fluid handler being inserted into.
        Storage<FluidVariant> fluidHandler = FluidStorage.SIDED.find(level, containerPos, containerEntity.getBlockState(), containerEntity, face);
        // Attempt to insert the fluid packet into the handler.
        if (fluidHandler != null && fluidHandler.supportsInsertion()) {
            long inserted = 0;
            // Convert millibuckets to Fabric droplets.
            long amount = fluidPacket.getAmount() * FabricEntrypoint.FLUID_CONVERSION_RATE;
            try (Transaction transaction = Transaction.openOuter()) {
                // Create a Fabric fluid variant from the Classic Pipes fluid data.
                FluidVariant fluidVariant = FluidVariant.of(fluid.getFluid(), fluid.getComponents());
                if (!fluidVariant.isBlank()) {
                    inserted = fluidHandler.insert(fluidVariant, amount, transaction);
                    transaction.commit();
                }
            }
            if (inserted >= amount) {
                return true;
            }
            // Reduce fluid packet size by the amount that was successfully inserted.
            fluidPacket.setAmount((int) ((amount - inserted) / FabricEntrypoint.FLUID_CONVERSION_RATE));
        }
        return false;
    }

    @Override
    public boolean canAccessFluidContainer(Level level, BlockPos containerPos, Direction face) {
        BlockState state = level.getBlockState(containerPos);
        // Pipe connections are handled elsewhere.
        if (state.getBlock() instanceof FluidPipeBlock) {
            return false;
        }
        Storage<FluidVariant> fluidHandler = FluidStorage.SIDED.find(level, containerPos, face);
        if (fluidHandler != null) {
            return fluidHandler.supportsExtraction() || fluidHandler.supportsInsertion();
        }
        return false;
    }

    @Override
    public boolean handleFluidExtraction(FluidPipeEntity pipe, BlockState pipeState, ServerLevel level, BlockPos containerPos, Direction face, int amount, Predicate<FluidWithData> predicate) {
        BlockState state = level.getBlockState(containerPos);
        // Pipes cannot extract from other pipes, and fluid pipes can't extract anything if they are already full.
        if (state.getBlock() instanceof FluidPipeBlock || pipe.totalAmount() >= FluidPipeEntity.CAPACITY) {
            return false;
        }
        // Get the fluid handler.
        Storage<FluidVariant> fluidHandler = FluidStorage.SIDED.find(level, containerPos, face);
        // Attempt fluid extraction.
        if (fluidHandler != null && fluidHandler.supportsExtraction()) {
            long extracted = 0;
            // Open a transaction.
            try (Transaction transaction = Transaction.openOuter()) {
                // Get the maximum amount that the pipe can extract.
                long amountToExtract = Math.min(amount, pipe.remainingCapacity()) * FabricEntrypoint.FLUID_CONVERSION_RATE;
                if (amountToExtract > 0) {
                    FluidVariant fluidVariant = FluidVariant.of(pipe.getFluid().getFluid(), pipe.getFluid().getComponents());
                    // Attempt to extract a fluid matching the fluid that's already in the pipe.
                    if (predicate.test(pipe.getFluid()) && !fluidVariant.isBlank()) {
                        extracted = fluidHandler.extract(fluidVariant, amountToExtract, transaction);
                    }
                    // Otherwise, if the pipe has no fluid, attempt to extract a new fluid from the handler.
                    if (extracted <= 0 && pipe.isEmpty()) {
                        Iterator<StorageView<FluidVariant>> iterator = fluidHandler.nonEmptyIterator();
                        // Iterate through tanks in the handler.
                        while (iterator.hasNext()) {
                            StorageView<FluidVariant> fluidStorage = iterator.next();
                            // Save the fluid data, so it isn't blanked during extraction if the tank is emptied.
                            FluidWithData fluid = new FluidWithData(fluidStorage.getResource().getFluid(), fluidStorage.getResource().getComponentsPatch());
                            if (predicate.test(fluid) && !fluidStorage.getResource().isBlank()) {
                                // Extract the first non-blank fluid that matches the predicate, and set the pipe to that fluid.
                                extracted = fluidHandler.extract(fluidStorage.getResource(), amountToExtract, transaction);
                                if (extracted > 0) {
                                    pipe.setFluid(fluid);
                                    break;
                                }
                            }
                        }
                    }
                    if (extracted > 0) {
                        transaction.commit();
                    }
                }
            }
            // Insert the extracted fluid packet into the pipe, converting back to millibuckets.
            if (extracted > 0) {
                pipe.insertFluidPacket(level, new FluidInPipe((int) (extracted / FabricEntrypoint.FLUID_CONVERSION_RATE), pipe.getTargetSpeed(), (short) 0, face.getOpposite(), face.getOpposite(), (short) 0));
                return true;
            }
        }
        return false;
    }

    @Override
    public FluidWithData getFluidFromStack(ItemStack stack) {
        // Get the item's fluid handler if it has one.
        Storage<FluidVariant> fluidHandler = FluidStorage.ITEM.find(stack, ContainerItemContext.withConstant(stack));
        if (stack.has(ClassicPipes.FLUID_DATA_COMPONENT)) {
            // Return the fluid from the Classic Pipes component, if present. e.g. from a fluid filter item.
            return stack.get(ClassicPipes.FLUID_DATA_COMPONENT);
        } else if (fluidHandler != null) {
            // Return the fluid in the first tank of the handler, if present.
            Iterator<StorageView<FluidVariant>> iterator = fluidHandler.nonEmptyIterator();
            if (iterator.hasNext()) {
                FluidVariant fluidVariant = iterator.next().getResource();
                return new FluidWithData(fluidVariant.getFluid(), fluidVariant.getComponentsPatch());
            }
        } else if (stack.getItem() instanceof BucketItem bucket) {
            // Return the fluid associated with a vanilla-style bucket item.
            return new FluidWithData(bucket.content, this.emptyFluidData());
        }
        // Return an empty fluid by default.
        return new FluidWithData(Fluids.EMPTY, this.emptyFluidData());
    }

    @Override
    public Component getFluidName(FluidWithData fluid) {
        return FluidVariantAttributes.getName(FluidVariant.of(fluid.getFluid(), fluid.getComponents()));
    }

    @Override
    public int getFluidTint(FluidModel fluidModel, FluidWithData fluid, BlockAndTintGetter level, BlockPos pos) {
        return FluidVariantRendering.getColor(FluidVariant.of(fluid.getFluid(), fluid.getComponents()), level, pos);
    }

}
