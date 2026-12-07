package jagm.classicpipes.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.PipeBlock;
import jagm.classicpipes.services.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Miscellaneous utility functions and objects. */
public class MiscUtil {

    public static final boolean DEBUG_MODE = false;

    // Comparators for sorting items in the request menu.
    public static final Comparator<Tuple<ItemStack, Boolean>> AMOUNT = Comparator.comparing(tuple -> tuple.a().getCount() - (tuple.b() ? 1 : 0));
    public static final Comparator<Tuple<ItemStack, Boolean>> NAME = Comparator.comparing(tuple -> tuple.a().getHoverName().getString());
    public static final Comparator<Tuple<ItemStack, Boolean>> MOD = Comparator.comparing(tuple -> Services.LOADER_SERVICE.getModName(modFromItem(tuple.a())));
    public static final Comparator<Tuple<ItemStack, Boolean>> CRAFTABLE = Comparator.comparing(Tuple::b);

    // Vanilla stack codec can't handle amounts over 99.
    public static final Codec<ItemStack> UNLIMITED_STACK_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Item.CODEC.fieldOf("id").forGetter(stack -> stack.getItem().builtInRegistryHolder()),
            Codec.INT.fieldOf("count").forGetter(ItemStack::getCount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(ItemStack::getComponentsPatch)
    ).apply(instance, ItemStack::new));

    public static final Codec<ItemStackWithSlot> UNLIMITED_STACK_WITH_SLOT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.UNSIGNED_BYTE.fieldOf("Slot").orElse(0).forGetter(ItemStackWithSlot::slot),
            Item.CODEC.fieldOf("id").forGetter(stackWithSlot -> stackWithSlot.stack().getItem().builtInRegistryHolder()),
            Codec.INT.fieldOf("count").forGetter(stackWithSlot -> stackWithSlot.stack().getCount()),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(stackWithSlot -> stackWithSlot.stack().getComponentsPatch())
    ).apply(instance, (slot, id, count, components) -> new ItemStackWithSlot(slot, new ItemStack(id, count, components))));

    // The stream codec for item stack has no restriction on stack size, so we don't need a custom unlimited codec for that.
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStackWithSlot> ITEM_STACK_WITH_SLOT_STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            ItemStackWithSlot::slot,
            ItemStack.STREAM_CODEC,
            ItemStackWithSlot::stack,
            ItemStackWithSlot::new
    );

    /**
     * @param name The location of the resource.
     * @return An identifier for the resource within the Classic Pipes namespace.
     */
    public static Identifier identifier(String name) {
        return Identifier.fromNamespaceAndPath(ClassicPipes.MOD_ID, name);
    }

    /**
     * @param registry The registry for the resource.
     * @param name The location of the resource.
     * @return A resource key for the resource within the Classic Pipes namespace.
     * @param <T> The type of the resource.
     */
    public static <T> ResourceKey<T> makeKey(ResourceKey<? extends Registry<T>> registry, String name) {
        return ResourceKey.create(registry, identifier(name));
    }

    /**
     * @param direction A direction.
     * @return The following direction, in a consistent order.
     */
    public static Direction nextDirection(Direction direction) {
        return Direction.from3DDataValue((direction.get3DDataValue() + 1) % 6);
    }

    /**
     * @param direction A direction.
     * @return The previous direction, in a consistent order.
     */
    public static Direction prevDirection(Direction direction) {
        return Direction.from3DDataValue((direction.get3DDataValue() + 5) % 6);
    }

    /**
     * @param stack An item stack.
     * @return If the given item stack contains a Classic Pipes pipe block.
     */
    public static boolean itemIsPipe(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem blockItem) {
            return blockItem.getBlock() instanceof PipeBlock;
        }
        return false;
    }

    /**
     * @param stack An item stack.
     * @return The ID of the mod that the item is from.
     */
    public static String modFromItem(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().split(":")[0];
    }

    /**
     * Merge an item stack into a list of unlimited-size item stacks without creating multiple stacks of the same item.
     * @param list The list to modify.
     * @param stack The stack to merge into the list.
     */
    public static void mergeStackIntoList(List<ItemStack> list, ItemStack stack) {
        if (!stack.isEmpty()) {
            boolean matched = false;
            for (ItemStack listStack : list) {
                if (ItemStack.isSameItemSameComponents(listStack, stack)) {
                    listStack.grow(stack.getCount());
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                list.add(stack.copy());
            }
        }
    }

    /**
     * @param stacks A collection of stacks.
     * @param stackToValue A function for getting the value of a stack (e.g. the item in an item stack or the fluid in a fluid stack)
     * @param tagSupplier A supplier of a stream of tags that can be applied to the given value type.
     * @return An optional containing a tag that matches all the provided stacks.
     * @param <V> The type of the values of the stacks.
     * @param <S> The type of the stacks.
     */
    public static <V, S> Optional<TagKey<?>> getTagEquivalent(Collection<S> stacks, Function<S, V> stackToValue, Supplier<Stream<HolderSet.Named<V>>> tagSupplier) {
        List<V> values = stacks.stream().map(stackToValue).toList();
        return tagSupplier.get().filter(tag -> areEquivalent(tag, values)).<TagKey<?>>map(HolderSet.Named::key).findFirst();
    }

    private static <V> boolean areEquivalent(HolderSet.Named<V> tag, List<V> values) {
        int count = tag.size();
        if (count != values.size()) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            V tagValue = tag.get(i).value();
            V value = values.get(i);
            if (!value.equals(tagValue)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Fallback method for when a container isn't being handled via the mod loader's APIs.
     * @param level The current level.
     * @param blockEntity The block entity of the block.
     * @param state The block state of the block.
     * @param pos The position of the block.
     * @return The container at the given block, or null.
     */
    public static Container getVanillaContainer(Level level, BlockEntity blockEntity, BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof WorldlyContainerHolder containerHolder) {
            return containerHolder.getContainer(state, level, pos);
        } else if ((blockEntity != null ? blockEntity : level.getBlockEntity(pos))  instanceof Container container) {
            if (container instanceof ChestBlockEntity && state.getBlock() instanceof ChestBlock chestBlock) {
                return ChestBlock.getContainer(chestBlock, state, level, pos, true);
            } else {
                return container;
            }
        }
        return null;
    }

    /**
     * Fallback method for when a container isn't being handled via the mod loader's APIs.
     * @param level The current level.
     * @param state The block state of the block.
     * @param pos The position of the block.
     * @return The container at the given block, or null.
     */
    public static Container getVanillaContainer(Level level, BlockState state, BlockPos pos) {
        return getVanillaContainer(level, null, state, pos);
    }

    /**
     * Fallback method for when a container isn't being handled via the mod loader's APIs.
     * @param level The current level.
     * @param blockEntity The block entity of the block.
     * @param state The block state of the block.
     * @param pos The position of the block.
     * @param face The face of the block to check.
     * @return True if a container is accessible at the given position and block face.
     */
    public static boolean canAccessVanillaContainer(Level level, BlockEntity blockEntity, BlockState state, BlockPos pos, Direction face) {
        Container container = getVanillaContainer(level, blockEntity, state, pos);
        return container instanceof WorldlyContainer worldlyContainer ? worldlyContainer.getSlotsForFace(face).length > 0 : container != null;
    }

    /**
     * Fallback method for when a container isn't being handled via the mod loader's APIs.
     * @param container The container that the item stack is being removed from.
     * @param slot The slot that the item stack is being removed from.
     * @param stack The item stack being removed.
     * @param face The face from which the item is being pulled out.
     * @return True if a given stack can be removed from the container in the given direction.
     */
    public static boolean canTakeItemFromVanillaContainer(Container container, int slot, ItemStack stack, Direction face) {
        if (!container.canTakeItem(new DummyContainer(), slot, stack)) {
            return false;
        } else {
            if (container instanceof WorldlyContainer worldlyContainer) {
                return worldlyContainer.canTakeItemThroughFace(slot, stack, face);
            }
            return true;
        }
    }

}
