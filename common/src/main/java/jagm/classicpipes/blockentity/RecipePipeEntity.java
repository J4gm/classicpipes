package jagm.classicpipes.blockentity;

import com.mojang.serialization.Codec;
import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.block.NetworkedPipeBlock;
import jagm.classicpipes.block.RecipePipeBlock;
import jagm.classicpipes.inventory.container.Filter;
import jagm.classicpipes.inventory.container.FilterContainer;
import jagm.classicpipes.inventory.menu.RecipePipeMenu;
import jagm.classicpipes.item.LabelItem;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.ItemInPipe;
import jagm.classicpipes.util.MiscUtil;
import jagm.classicpipes.util.RequestedItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.*;

/** Networked pipe that routes ingredients for crafting and processing recipes and returns the results. */
public class RecipePipeEntity extends NetworkedPipeEntity implements MenuProvider {

    // Cooldown between result extraction attempts.
    private static final byte DEFAULT_COOLDOWN = 8;

    // The filter containing the recipe.
    private final FilterContainer filter;
    // The direction in which the corresponding item for each filter slot will be sent.
    private final Direction[] slotDirections;
    // The list of ingredients queued up for crafting.
    private final List<List<ItemStack>> heldItems;
    // The number of items that the pipe is expecting as a result of recipes.
    private int waitingForCraft;
    // True if the adjacent crafter has been triggered and the result has not yet arrived in the pipe.
    private boolean crafterTicked;
    // Number of ticks before the next attempt to extract a recipe result from the adjacent container.
    private byte cooldown;
    // True if this pipe should only process one recipe at a time.
    private boolean blockingMode;

    public RecipePipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.RECIPE_PIPE_ENTITY, pos, state);
        this.filter = new FilterContainer(this, 10, true);
        this.slotDirections = new Direction[10];
        List<Direction> buttonDirections = this.getDirectionsForButtons(state);
        Arrays.fill(this.slotDirections, buttonDirections.isEmpty() ? Direction.DOWN : buttonDirections.getFirst());
        this.heldItems = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            List<ItemStack> list = new ArrayList<>();
            this.heldItems.add(list);
        }
        this.blockingMode = true;
    }

    public Direction[] getSlotDirections() {
        return this.slotDirections;
    }

    public void setSlotDirection(int slot, Direction direction) {
        this.slotDirections[slot] = direction;
    }

    @Override
    public void tickServer(ServerLevel level, BlockPos pos, BlockState state) {
        super.tickServer(level, pos, state);
        BlockPos crafterPos = pos.relative(this.slotDirections[9]);
        if (this.crafterTicked && this.hasNetwork()) {
            // If crafterTicked is true at the beginning of the tick, something has gone wrong. Most likely the crafter jammed.
            for (RequestedItem requestedItem : this.getNetwork().getRequestedItems()) {
                if (requestedItem.matches(this.getResult(), true)) {
                    // Inform the player that a crafter has jammed.
                    requestedItem.sendMessage(level, Component.translatable("chat." + ClassicPipes.MOD_ID + ".crafter_jammed", crafterPos.toShortString()).withStyle(ChatFormatting.RED));
                }
            }
            // Clear the network's item requests so the player can resolve the jam.
            this.getNetwork().resetRequests(level);
            // Reset the recipe pipe.
            this.crafterTicked = false;
            this.waitingForCraft = 0;
            this.setChanged();
            level.sendBlockUpdated(pos, state, state, 2);
        } else if (this.waitingForCraft > 0) {
            BlockEntity container = level.getBlockEntity(crafterPos);
            // If there is an adjacent crafter.
            if (container instanceof CrafterBlockEntity crafter) {
                // Quick and dirty way of checking all ingredients have been placed into the crafter. Probably needs a cleaner solution, so it's not held up by other activity.
                if (this.isEmpty()) {
                    // Trigger the crafter.
                    level.scheduleTick(crafterPos, crafter.getBlockState().getBlock(), 0);
                    level.playSound(null, crafterPos, SoundEvents.CRAFTER_CRAFT, SoundSource.BLOCKS);
                    this.crafterTicked = true;
                }
            } else if (this.cooldown-- <= 0) {
                // Attempt to extract the result of a recipe from the adjacent container if it's not a crafter.
                if (!(container instanceof ItemPipeEntity) && Services.LOADER_SERVICE.extractSpecificItem(this, level, crafterPos, this.slotDirections[9].getOpposite(), this.getResult().copyWithCount(1))) {
                    level.sendBlockUpdated(pos, state, state, 2);
                    this.setChanged();
                }
                this.cooldown = DEFAULT_COOLDOWN;
            }
        } else if (!this.queued.isEmpty()) {
            this.addQueuedItems(level, false);
        }
    }

    @Override
    public void update(ServerLevel level, BlockState state, BlockPos pos, Direction direction, boolean wasConnected) {
        super.update(level, state, pos, direction, wasConnected);
        this.checkSlotDirections();
    }

    @Override
    protected void initialiseNetworking(ServerLevel level, BlockState state, BlockPos pos) {
        super.initialiseNetworking(level, state, pos);
        this.checkSlotDirections();
    }

    // Check that all slot directions are valid, and set them to a valid direction if not.
    private void checkSlotDirections() {
        List<Direction> buttonDirections = this.getDirectionsForButtons(this.getBlockState());
        if (!buttonDirections.isEmpty()) {
            for (int i = 0; i < this.slotDirections.length; i++) {
                if (!buttonDirections.contains(this.slotDirections[i])) {
                    this.slotDirections[i] = buttonDirections.getFirst();
                    this.setChanged();
                }
            }
        }
    }

    @Override
    public void eject(ServerLevel level, BlockPos pos, ItemInPipe item) {
        // List of ingredient slots this item could go into.
        List<Integer> matchingSlots = new ArrayList<>();
        ItemStack stack = item.getStack().copy();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack slotStack = this.filter.getItem(slot);
            // If the item is an ingredient for the recipe, store the ingredient slots it could go into.
            if (!(stack.getItem() instanceof LabelItem) && ItemStack.isSameItemSameComponents(slotStack, stack) || slotStack.getItem() instanceof LabelItem labelItem && labelItem.itemMatches(slotStack, stack)) {
                matchingSlots.add(slot);
            }
        }
        if (!matchingSlots.isEmpty()) {
            // This is an ingredient of the recipe.
            while (!stack.isEmpty()) {
                // Distribute the stack equally between all matching ingredient slots, prioritising the one with the least items.
                int minSlot = matchingSlots.getFirst();
                int minAmount = 0;
                for (ItemStack heldStack : this.heldItems.get(minSlot)) {
                    minAmount += heldStack.getCount();
                }
                for (int slot : matchingSlots) {
                    int slotAmount = 0;
                    for (ItemStack heldStack : this.heldItems.get(slot)) {
                        slotAmount += heldStack.getCount();
                    }
                    if (slotAmount < minAmount) {
                        minSlot = slot;
                        minAmount = slotAmount;
                    }
                }
                MiscUtil.mergeStackIntoList(this.heldItems.get(minSlot), stack.copyWithCount(1));
                stack.shrink(1);
            }
        } else {
            // This is not an ingredient of the recipe so just do a normal ejection.
            super.eject(level, pos, item);
        }
        this.attemptCraft();
        this.setChanged();
    }

    // Check if all ingredients are present and attempt a craft if they are.
    private void attemptCraft() {
        // If we are not waiting for the result of any craft, or blocking mode is disabled.
        if (this.waitingForCraft == 0 || !this.blockingMode) {
            // The number of items that can be crafted with the present ingredients.
            int readyToCraft = Integer.MAX_VALUE;
            // Check each ingredient slot.
            for (int slot = 0; slot < 9; slot++) {
                if (!this.filter.getItem(slot).isEmpty()) {
                    // Count the amount of the ingredient.
                    // There are multiple stacks instead of one big stack because multiple types of item could match one ingredient.
                    int heldAmount = 0;
                    for (ItemStack heldStack : this.heldItems.get(slot)) {
                        heldAmount += heldStack.getCount();
                    }
                    // Set the amount ready to craft to the minimum ingredient count.
                    readyToCraft = Math.min(readyToCraft, heldAmount / this.filter.getItem(slot).getCount());
                }
                BlockState state = this.getBlockState();
                // Check that the ingredient is being sent in a valid direction and not back into the network.
                if (!this.filter.getItem(slot).isEmpty() && !state.getValue(RecipePipeBlock.PROPERTY_BY_DIRECTION.get(this.slotDirections[slot])).equals(NetworkedPipeBlock.ConnectionState.UNLINKED)) {
                    // If there is something wrong with the direction then nothing can be crafted.
                    readyToCraft = 0;
                    if (this.getLevel() instanceof ServerLevel serverLevel && this.hasNetwork()) {
                        for (RequestedItem requestedItem : this.getNetwork().getRequestedItems()) {
                            if (requestedItem.matches(this.getResult(), true)) {
                                // Inform the player that something went wrong.
                                requestedItem.sendMessage(serverLevel, Component.translatable("chat." + ClassicPipes.MOD_ID + ".missing_recipe_pipe_direction", this.getBlockPos().toShortString()).withStyle(ChatFormatting.RED));
                            }
                        }
                        // Reset the crafter.
                        this.crafterTicked = false;
                        this.waitingForCraft = 0;
                        // Clear the network's item requests.
                        this.getNetwork().resetRequests(serverLevel);
                        this.setChanged();
                        serverLevel.sendBlockUpdated(this.getBlockPos(),state, state, 2);
                    }
                    break;
                }
            }
            // If there is at least one set of ingredients ready.
            if (readyToCraft > 0 && readyToCraft < Integer.MAX_VALUE) {
                // Cached map of the locations of adjacent crafters.
                Map<Direction, CrafterBlockEntity> crafters = new HashMap<>();
                // Runs once in blocking mode, otherwise runs for as many times as there are ingredients available.
                for (int i = 0; i < (this.blockingMode ? 1 : readyToCraft); i++) {
                    // For each ingredient.
                    for (int slot = 0; slot < 9; slot++) {
                        ItemStack ingredient = this.filter.getItem(slot);
                        // Check for a crafter in the direction the ingredient is being sent and configure its slots.
                        if (crafters.containsKey(this.slotDirections[slot])) {
                            crafters.get(this.slotDirections[slot]).setSlotState(slot, !ingredient.isEmpty());
                        } else if (this.getLevel() != null && this.getLevel().getBlockEntity(this.getBlockPos().relative(this.slotDirections[slot])) instanceof CrafterBlockEntity crafter) {
                            crafters.put(this.slotDirections[slot], crafter);
                            //TODO set all crafter slots states to be blocked by default.
                            crafter.setSlotState(slot, !ingredient.isEmpty());
                        }
                        if (!ingredient.isEmpty()) {
                            int ingredientRemaining = ingredient.getCount();
                            // Repeat in case of multiple item types.
                            while (ingredientRemaining > 0) {
                                ItemStack heldStack = this.heldItems.get(slot).getFirst();
                                int amountToTake = Math.min(heldStack.getCount(), ingredientRemaining);
                                // Send the ingredient into the crafter.
                                this.queued.add(new ItemInPipe(
                                        heldStack.copyWithCount(amountToTake),
                                        ItemInPipe.DEFAULT_SPEED,
                                        ItemInPipe.HALFWAY,
                                        Direction.DOWN,
                                        this.slotDirections[slot],
                                        false,
                                        (short) 0
                                ));
                                // Shrink the held stack.
                                heldStack.shrink(amountToTake);
                                if (heldStack.isEmpty()) {
                                    this.heldItems.get(slot).removeFirst();
                                }
                                ingredientRemaining -= amountToTake;
                            }
                        }
                    }
                    // Increase the number of expected results.
                    this.waitingForCraft += this.getResult().getCount();
                }
            }
        }
    }

    /**
     * @return The resulting item stack of the programmed recipe.
     */
    public ItemStack getResult() {
        return this.filter.getItem(9).copy();
    }

    /**
     * @return The list of ingredients.
     */
    public List<ItemStack> getIngredients() {
        List<ItemStack> ingredients = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack ingredient = this.filter.getItem(i).copy();
            if (!ingredient.isEmpty()) {
                ingredients.add(ingredient);
            }
        }
        return ingredients;
    }

    /**
     * @return The list of ingredients with identical items collated into one stack.
     */
    public List<ItemStack> getIngredientsCollated() {
        List<ItemStack> collated = new ArrayList<>();
        for (ItemStack ingredient : this.getIngredients()) {
            MiscUtil.mergeStackIntoList(collated, ingredient);
        }
        return collated;
    }

    /**
     * @return The list of items being held for use as ingredients in the recipe, indexed by slot.
     */
    public List<List<ItemStack>> getHeldItems() {
        return heldItems;
    }

    /**
     * Drop the held ingredients onto the ground.
     * @param serverLevel The current level.
     * @param pos The position of this pipe.
     */
    public void dropHeldItems(ServerLevel serverLevel, BlockPos pos) {
        for (List<ItemStack> list : this.heldItems) {
            for (ItemStack stack : list) {
                if (!stack.isEmpty()) {
                    // Centre the item.
                    ItemEntity droppedItem = new ItemEntity(serverLevel, pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F, stack);
                    droppedItem.setDefaultPickUpDelay();
                    // Spawn the item.
                    serverLevel.addFreshEntity(droppedItem);
                }
            }
        }
        // Clear held item lists.
        this.heldItems.forEach(List::clear);
    }

    @Override
    public void disconnect(ServerLevel level) {
        this.dropHeldItems(level, this.getBlockPos());
        super.disconnect(level);
    }

    @Override
    public void setRemoved() {
        // This method is overridden so that we can call super.disconnect instead of this.disconnect.
        // We want the recipe pipe to drop its held items when it disconnects from the network due to being physically separated,
        // but not when it disconnects due to being unloaded as this causes a dupe bug.
        // Needs a cleaner solution.
        if (this.getLevel() instanceof ServerLevel serverLevel) {
            super.disconnect(serverLevel);
        }
        this.remove = true;
    }

    @Override
    public void insertPipeItem(Level level, ItemInPipe item) {
        ItemStack stack = item.getStack();
        // If the inserted item matches a recipe result that the pipe is waiting for.
        if (!stack.isEmpty() && this.waitingForCraft > 0 && item.getFromDirection().equals(this.slotDirections[9]) && ItemStack.isSameItemSameComponents(this.getResult(), stack)) {
            // Decrease the number of items being waited for.
            this.waitingForCraft -= stack.getCount();
            // Craft was successful so this can be reset.
            this.crafterTicked = false;
            if (this.waitingForCraft <= 0) {
                // Clamp the value to above zero.
                this.waitingForCraft = 0;
                // Attempt another craft now that this one is finished.
                this.attemptCraft();
            }
        }
        super.insertPipeItem(level, item);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container." + ClassicPipes.MOD_ID + ".recipe_pipe");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new RecipePipeMenu(id, playerInventory, this.filter, this.slotDirections, this.getDirectionsForButtons(this.getBlockState()), this.getBlockPos(), this.blockingMode);
    }

    /**
     * @param state The pipe's block state.
     * @return A list of directions that ingredients can be sent.
     */
    public List<Direction> getDirectionsForButtons(BlockState state) {
        List<Direction> availableDirections = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            if (state.getValue(NetworkedPipeBlock.PROPERTY_BY_DIRECTION.get(direction)).equals(NetworkedPipeBlock.ConnectionState.UNLINKED)) {
                availableDirections.add(direction);
            }
        }
        return availableDirections;
    }

    @Override
    protected void loadAdditional(ValueInput valueInput) {
        this.filter.clearContent();
        this.heldItems.forEach(List::clear);
        super.loadAdditional(valueInput);
        ValueInput.TypedInputList<Byte> directionsByteList = valueInput.listOrEmpty("slot_directions", Codec.BYTE);
        int i = 0;
        for (byte directionByte : directionsByteList) {
            if (i >= 10) {
                break;
            }
            this.slotDirections[i] = Direction.from3DDataValue(directionByte);
            i++;
        }
        ValueInput.TypedInputList<ItemStackWithSlot> filterList = valueInput.listOrEmpty("filter", MiscUtil.UNLIMITED_STACK_WITH_SLOT_CODEC);
        for (ItemStackWithSlot slotStack : filterList) {
            this.filter.setItem(slotStack.slot(), slotStack.stack());
        }
        ValueInput.TypedInputList<List<ItemStack>> heldItemList = valueInput.listOrEmpty("held_items", ExtraCodecs.compactListCodec(MiscUtil.UNLIMITED_STACK_CODEC));
        i = 0;
        for (List<ItemStack> list : heldItemList) {
            this.heldItems.set(i, new ArrayList<>(list));
            i++;
            if (i >= 9) {
                break;
            }
        }
        this.waitingForCraft = valueInput.getIntOr("waiting_for_craft", 0);
        this.crafterTicked = valueInput.getBooleanOr("crafter_ticked", false);
        this.cooldown = valueInput.getByteOr("cooldown", DEFAULT_COOLDOWN);
        this.blockingMode = valueInput.getBooleanOr("blocking_mode", true);
    }

    @Override
    protected void saveAdditional(ValueOutput valueOutput) {
        super.saveAdditional(valueOutput);
        ValueOutput.TypedOutputList<Byte> directionsByteList = valueOutput.list("slot_directions", Codec.BYTE);
        for (Direction direction : this.slotDirections) {
            directionsByteList.add(direction == null ? (byte) 0 : (byte) direction.get3DDataValue());
        }
        ValueOutput.TypedOutputList<ItemStackWithSlot> filterList = valueOutput.list("filter", MiscUtil.UNLIMITED_STACK_WITH_SLOT_CODEC);
        for (int slot = 0; slot < this.filter.getContainerSize(); slot++) {
            ItemStack stack = this.filter.getItem(slot);
            if (!stack.isEmpty()) {
                filterList.add(new ItemStackWithSlot(slot, stack));
            }
        }
        ValueOutput.TypedOutputList<List<ItemStack>> heldItemList = valueOutput.list("held_items", ExtraCodecs.compactListCodec(MiscUtil.UNLIMITED_STACK_CODEC));
        for (List<ItemStack> list : this.heldItems) {
            heldItemList.add(list);
        }
        valueOutput.putInt("waiting_for_craft", this.waitingForCraft);
        valueOutput.putBoolean("crafter_ticked", this.crafterTicked);
        valueOutput.putByte("cooldown", this.cooldown);
        valueOutput.putBoolean("blocking_mode", this.blockingMode);
    }

    public Filter getFilter() {
        return this.filter;
    }

    public void setBlockingMode(boolean blockingMode) {
        this.blockingMode = blockingMode;
    }

    public boolean isBlockingMode() {
        return this.blockingMode;
    }
}
