package jagm.classicpipes.util;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.blockentity.*;
import jagm.classicpipes.inventory.menu.RequestMenu;
import jagm.classicpipes.item.LabelItem;
import jagm.classicpipes.item.ModLabelItem;
import jagm.classicpipes.item.TagLabelItem;
import jagm.classicpipes.network.ClientBoundItemListPayload;
import jagm.classicpipes.services.Services;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** Object defining a pipe network, held by the assigned pipe network controller. */
public class PipeNetwork {

    private static final byte DEFAULT_COOLDOWN = 40; // 2 seconds between client updates.

    private final BlockPos pos;
    private final Set<RoutingPipeEntity> routingPipes;
    private final Set<NetworkedPipeEntity> defaultRoutes;
    private final Set<ProviderPipe> providerPipes;
    private final Set<StockingPipeEntity> stockingPipes;
    private final Set<MatchingPipe> matchingPipes;
    private final Set<RecipePipeEntity> recipePipes;
    private SortingMode sortingMode;
    private boolean cacheChanged;
    private byte cacheCooldown;
    private final List<RequestedItem> requestedItems;

    public PipeNetwork(BlockPos pos, SortingMode sortingMode) {
        this.routingPipes = new HashSet<>();
        this.defaultRoutes = new HashSet<>();
        this.providerPipes = new LinkedHashSet<>();
        this.stockingPipes = new HashSet<>();
        this.matchingPipes = new HashSet<>();
        this.recipePipes = new HashSet<>();
        this.sortingMode = sortingMode;
        this.pos = pos;
        this.cacheChanged = false;
        this.cacheCooldown = (byte) 0;
        this.requestedItems = new ArrayList<>();
    }

    public PipeNetwork(BlockPos pos) {
        this(pos, SortingMode.AMOUNT_DESCENDING);
    }

    // Get the amount of an item that can be crafted.
    private Tuple<Integer, Boolean> amountCraftable(ItemStack stack, int requiredAmount, BlockPos requestPos, RequestState requestState, List<ItemStack> itemsInThisBranch, boolean matchComponents) {
        int amount = 0;
        boolean hasRecipe = false;
        // Save the size of the missing stacks list, so it can be truncated later if a new crafting option is found.
        int missingStacksSize = requestState.missingStacksSize();
        boolean isLabel = stack.getItem() instanceof LabelItem;
        for (RecipePipeEntity recipePipe : this.recipePipes) {
            ItemStack resultStack = recipePipe.getResult();
            // Check if the recipe pipe output matches the item we're trying to craft.
            if (!isLabel && (matchComponents ? ItemStack.isSameItemSameComponents(resultStack, stack) : ItemStack.isSameItem(resultStack, stack)) || isLabel && ((LabelItem)stack.getItem()).itemMatches(stack, resultStack)) {
                hasRecipe = true;
                // Truncate the missing stacks list because those missing ingredients were from a previous recipe pipe, and now we've found a new crafting option.
                requestState.reduceMissingStacks(missingStacksSize);
                // Get the ingredients of the recipe.
                List<ItemStack> ingredients = recipePipe.getIngredientsCollated();
                // Calculate the number of times the crafting operation needs to be performed to get the requested amount of items.
                int requiredCrafts = Math.ceilDiv(requiredAmount, resultStack.getCount());
                // Keep track of whether this recipe sequence is a loop (e.g. ingots -> nuggets -> ingots -> ...)
                boolean loopFound = false;
                // Check for loops.
                for (ItemStack ingredientStack : ingredients) {
                    for (ItemStack branchStack : itemsInThisBranch) {
                        if (ItemStack.isSameItemSameComponents(branchStack, ingredientStack)) {
                            // Save the size of the missing stacks list, so these missing stacks can be removed later if a new crafting option is found.
                            // TODO I forgot if/why this is necessary. Investigate.
                            missingStacksSize = requestState.missingStacksSize();
                            // Add this ingredient as a missing stack, even though it can be crafted, to avoid infinite recursion.
                            requestState.addMissingStack(ingredientStack.copyWithCount(ingredientStack.getCount() * requiredCrafts));
                            loopFound = true;
                            break;
                        }
                    }
                    if (loopFound) {
                        break;
                    }
                }
                if (!loopFound) {
                    int possibleCrafts = requiredCrafts;
                    // Figure out how many crafting operations we can perform with this recipe pipe and the available resources.
                    for (ItemStack ingredientStack : ingredients) {
                        // Save the ingredient to a new branch item list so the sub-method can check for loops.
                        List<ItemStack> newBranchItems = new ArrayList<>(itemsInThisBranch);
                        newBranchItems.add(ingredientStack);
                        // Back up the request state because we're just counting items, not scheduling them.
                        RequestState backupState = requestState.copy();
                        // Get the required amount of the ingredient.
                        int requiredIngredientAmount = ingredientStack.getCount() * requiredCrafts;
                        // Get the amount of the ingredient that the network can provide.
                        int ingredientAmount = this.availableAmount(ingredientStack.copyWithCount(requiredIngredientAmount), recipePipe.getBlockPos(), requestState, newBranchItems, true);
                        // Calculate a new minimum number of possible crafts based on how much of the ingredient is available.
                        possibleCrafts = Math.min(possibleCrafts, ingredientAmount / ingredientStack.getCount());
                        // Restore from backup.
                        requestState.restore(backupState);
                    }
                    if (possibleCrafts > 0) {
                        // Save the missing stack list size for later truncation again.
                        int missingStacksSize2 = requestState.missingStacksSize();
                        // Let the new operations apply themselves to the request state this time.
                        for (ItemStack ingredientStack : ingredients) {
                            List<ItemStack> newBranchItems = new ArrayList<>(itemsInThisBranch);
                            newBranchItems.add(ingredientStack);
                            int possibleIngredientAmount = ingredientStack.getCount() * possibleCrafts;
                            this.availableAmount(ingredientStack.copyWithCount(possibleIngredientAmount), recipePipe.getBlockPos(), requestState, newBranchItems, true);
                        }
                        // Truncate missing stacks. Missing ingredients were already added to the list during counting, and preserved during request state backup.
                        // Using these missing stacks instead would produce an incorrect, lower number of missing items.
                        requestState.reduceMissingStacks(missingStacksSize2);
                        // Calculate the amount to schedule.
                        int amountToDeliver = Math.min(resultStack.getCount() * possibleCrafts, requiredAmount);
                        amount += amountToDeliver;
                        // Schedule delivery of the crafting result.
                        requestState.scheduleItemRouting(requestPos, resultStack.copyWithCount(amountToDeliver));
                        // Calculate how much is still needed.
                        requiredAmount -= resultStack.getCount() * possibleCrafts;
                        // Lock in the missing stacks.
                        // TODO I forgot if/why this is necessary. Investigate.
                        missingStacksSize = requestState.missingStacksSize();
                        // Add the crafted item to the request state.
                        requestState.addCraftedItem(resultStack);
                        // Add the by-product to the request state.
                        if (requiredAmount <= 0) {
                            if (requiredAmount < 0) {
                                requestState.addSpareStack(resultStack.copyWithCount(-requiredAmount));
                            }
                            break;
                        }
                    }
                }
            }
        }
        return new Tuple<>(amount, hasRecipe);
    }

    // Get the amount available without crafting.
    private int amountInNetwork(ItemStack stack, BlockPos requestPos, RequestState requestState, boolean matchComponents) {
        int amount = 0;
        boolean isLabel = stack.getItem() instanceof LabelItem;
        // Check for available items in the by-product of scheduled crafting operations.
        for (ItemStack spareStack : requestState.getSpareStacks()) {
            if (isLabel) {
                // Match the label rather than the item.
                if (((LabelItem)stack.getItem()).itemMatches(stack, spareStack)) {
                    int spareAmount = Math.min(spareStack.getCount(), stack.getCount());
                    if (spareAmount > 0) {
                        // Schedule the by-product to be routed to fulfil this request.
                        amount += spareAmount;
                        requestState.scheduleItemRouting(requestPos, spareStack.copyWithCount(spareAmount));
                        spareStack.shrink(spareAmount);
                    }
                    // Break if there's enough by-product to fulfil this request.
                    if (amount >= stack.getCount()) {
                        break;
                    }
                }
            } else if (matchComponents ? ItemStack.isSameItemSameComponents(spareStack, stack) : ItemStack.isSameItem(spareStack, stack)) {
                int spareAmount = Math.min(spareStack.getCount(), stack.getCount());
                if (spareAmount > 0) {
                    // Schedule the by-product to be routed to fulfil this request.
                    amount += spareAmount;
                    requestState.scheduleItemRouting(requestPos, spareStack.copyWithCount(spareAmount));
                    spareStack.shrink(spareAmount);
                }
                // Break if there's enough by-product to fulfil this request.
                if (amount >= stack.getCount() || matchComponents) {
                    break;
                }
            }
        }
        // Clean up empty by-product stacks.
        requestState.getSpareStacks().removeIf(ItemStack::isEmpty);
        if (amount < stack.getCount()) {
            // Check for available items in containers attached to the network.
            for (ProviderPipe providerPipe : this.providerPipes) {
                for (ItemStack cacheStack : providerPipe.getCache()) {
                    if (isLabel) {
                        // Match the label rather than the item.
                        if (((LabelItem)stack.getItem()).itemMatches(stack, cacheStack)) {
                            // Reduce amount, accounting for other operations that have already requested items from this container.
                            int amountProvidable = Math.min(stack.getCount() - amount, cacheStack.getCount() - requestState.amountAlreadyWithdrawing(providerPipe, cacheStack));
                            if (amountProvidable > 0) {
                                // Schedule the withdrawal and routing of an item from this container.
                                amount += amountProvidable;
                                requestState.scheduleItemWithdrawal(providerPipe, cacheStack.copyWithCount(amountProvidable));
                                requestState.scheduleItemRouting(requestPos, cacheStack.copyWithCount(amountProvidable));
                            }
                            // Break if enough of the item has been scheduled for withdrawal
                            if (amount >= stack.getCount()) {
                                break;
                            }
                        }
                    } else if (matchComponents ? ItemStack.isSameItemSameComponents(cacheStack, stack) : ItemStack.isSameItem(cacheStack, stack)) {
                        // Reduce amount, accounting for other operations that have already requested items from this container.
                        int amountProvidable = Math.min(stack.getCount() - amount, cacheStack.getCount() - requestState.amountAlreadyWithdrawing(providerPipe, cacheStack));
                        if (amountProvidable > 0) {
                            // Schedule the withdrawal and routing of an item from this container.
                            amount += amountProvidable;
                            requestState.scheduleItemWithdrawal(providerPipe, cacheStack.copyWithCount(amountProvidable));
                            requestState.scheduleItemRouting(requestPos, cacheStack.copyWithCount(amountProvidable));
                        }
                        // Break if enough of the item has been scheduled for withdrawal
                        if (amount >= stack.getCount() || matchComponents) {
                            break;
                        }
                    }
                }
                // Break if enough of the item has been scheduled for withdrawal
                if (amount >= stack.getCount()) {
                    break;
                }
            }
        }
        return amount;
    }

    // Get the total available amount of an item, both retrievable and craftable.
    private int availableAmount(ItemStack stack, BlockPos requestPos, RequestState requestState, List<ItemStack> itemsInThisBranch, boolean matchComponents) {
        // Get the amount available without crafting.
        int amount = this.amountInNetwork(stack, requestPos, requestState, matchComponents);
        if (amount < stack.getCount()) {
            // Get the amount that can be crafted.
            Tuple<Integer, Boolean> tuple = this.amountCraftable(stack, stack.getCount() - amount, requestPos, requestState, itemsInThisBranch, matchComponents);
            amount += tuple.a();
            // If the required amount of the item can't be crafted, add it to the list of missing items.
            if (!tuple.b()) {
                requestState.addMissingStack(stack.copyWithCount(stack.getCount() - amount));
            }
        }
        return amount;
    }

    /**
     * Request an item from a pipe network and begin the process of fulfilling that request.
     * @param level The current level.
     * @param stack The stack being requested.
     * @param requestPos The location of the pipe where the requested item should be sent.
     * @param player The player who made the request.
     * @param partialRequests True if the request should still be fulfilled if the full amount could not be requested.
     * @param matchComponents True if the network should only fulfil the request using exact matches of the item.
     */
    public void request(ServerLevel level, ItemStack stack, BlockPos requestPos, Player player, boolean partialRequests, boolean matchComponents) {
        // Initialise a new request state.
        RequestState requestState = new RequestState();
        // Find out how much of the item can be crafted or directly retrieved.
        int amount = this.availableAmount(stack, requestPos, requestState, new ArrayList<>(), matchComponents);
        if (amount < stack.getCount()) { // There are not enough items to fulfil the request.
            if (partialRequests) { // TODO & amount > 0? Oversight might be creating air requests. Investigate.
                // If partial requests are enabled, re-run the request with the available amount.
                this.request(level, stack.copyWithCount(amount), requestPos, player, false, matchComponents);
            } else if (player != null) {
                // If the request failed, provide feedback to the player who made the request.
                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".missing_item.a", stack.getCount(), stack.getItemName()).withStyle(ChatFormatting.RED));
                for (ItemStack missingStack : requestState.collateMissingStacks()) {
                    if (missingStack.getItem() instanceof TagLabelItem) {
                        String label = missingStack.get(ClassicPipes.LABEL_COMPONENT);
                        if (label != null) {
                            MutableComponent tagTranslation = Component.translatableWithFallback(TagLabelItem.labelToTranslationKey(label), "");
                            if (!tagTranslation.getString().isEmpty()) {
                                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".missing_item.translated_tag", missingStack.getCount(), "#" + label, tagTranslation).withStyle(ChatFormatting.YELLOW));
                            } else {
                                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".missing_item.b", missingStack.getCount(), "#" + label).withStyle(ChatFormatting.YELLOW));
                            }
                        }
                    } else if (missingStack.getItem() instanceof ModLabelItem) {
                        String label = missingStack.get(ClassicPipes.LABEL_COMPONENT);
                        if (label != null) {
                            player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".missing_item.mod", missingStack.getCount(), Services.LOADER_SERVICE.getModName(label)).withStyle(ChatFormatting.YELLOW));
                        }
                    } else {
                        player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".missing_item.b", missingStack.getCount(), missingStack.getItemName()).withStyle(ChatFormatting.YELLOW));
                    }
                }
            }
        } else { // Enough items can be retrieved or crafted to fulfil the request.
            String playerName = player != null ? player.getPlainTextName() : "";
            // Save the current size of the requested item list, so it can be truncated later if cancelled.
            int requestedItemsSize = this.requestedItems.size();
            // Load all the requested items from the request state into the requested item list.
            for (Map.Entry<BlockPos, List<ItemStack>> entry : requestState.getItemsToRoute().entrySet()) {
                for (ItemStack routeStack : entry.getValue()) {
                    this.requestedItems.add(new RequestedItem(routeStack, entry.getKey(), playerName));
                }
            }
            // Track if a pipe fails to retrieve an item for whatever reason.
            boolean success = true;
            // Withdraw from containers everything that needs to be retrieved to fulfil the request.
            for (Map.Entry<ProviderPipe, List<ItemStack>> entry : requestState.getItemsToWithdraw().entrySet()) {
                for (ItemStack withdrawStack : entry.getValue()) {
                    // Track if the pipe failed to retrieve this item.
                    boolean withdrawalSuccessful = false;
                    for (ItemStack cacheStack : entry.getKey().getCache()) {
                        if (ItemStack.isSameItemSameComponents(cacheStack, withdrawStack)) {
                            int amountToExtract = Math.min(cacheStack.getCount(), withdrawStack.getCount());
                            // Attempt item extraction.
                            withdrawalSuccessful = entry.getKey().extractItem(level, cacheStack.copyWithCount(amountToExtract));
                            break;
                        }
                    }
                    if (!withdrawalSuccessful) {
                        success = false;
                        // Truncate the requested item list back to the size it was before this request started being fulfilled, so that those items become available for future requests.
                        while (this.requestedItems.size() > requestedItemsSize) {
                            this.requestedItems.removeLast();
                        }
                        // Send feedback to the player.
                        if (player != null) {
                            player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".could_not_extract", stack.getCount(), stack.getItemName(), entry.getKey().getProviderPipePos().toShortString()).withStyle(ChatFormatting.RED));
                        }
                        break;
                    }
                }
                if (!success) {
                    break;
                }
            }
            if (success && player != null) {
                player.awardStat(ClassicPipes.ITEMS_REQUESTED_STAT, stack.getCount());
                ClassicPipes.REQUEST_ITEM_TRIGGER.trigger((ServerPlayer) player, stack, requestState.getUniqueCrafts());
                player.sendSystemMessage(Component.translatable("chat." + ClassicPipes.MOD_ID + ".requested", stack.getCount(), stack.getItemName()).withStyle(ChatFormatting.GREEN));
            }
        }
    }

    /**
     * Tick the pipe network.
     * @param level The current level.
     */
    public void tick(ServerLevel level) {
        int updatablePipesCount = this.providerPipes.size() + this.matchingPipes.size() + this.stockingPipes.size();
        // Randomly update the pipes in the network to keep them up to date with non-updating containers like storage drawer controllers.
        // TODO Check this, I think it's broken.
        int pipeToUpdate = level.getRandom().nextInt(Math.max(100, updatablePipesCount));
        if (pipeToUpdate < this.providerPipes.size()) {
            int i = 0;
            for (ProviderPipe providerPipe : this.providerPipes) {
                if (i == pipeToUpdate) {
                    Direction facing = providerPipe.getFacing();
                    if (facing != null) {
                        providerPipe.updateCache();
                    }
                    break;
                }
                i++;
            }
        } else if (pipeToUpdate < this.providerPipes.size() + this.matchingPipes.size()) {
            int i = 0;
            for (MatchingPipe matchingPipe : this.matchingPipes) {
                if (i == pipeToUpdate) {
                    matchingPipe.updateCache();
                    break;
                }
                i++;
            }
        } else if (pipeToUpdate < updatablePipesCount) {
            int i = 0;
            for (StockingPipeEntity stockingPipe : this.stockingPipes) {
                if (i == pipeToUpdate) {
                    stockingPipe.updateCache();
                    break;
                }
                i++;
            }
        }
        if (this.cacheChanged && this.cacheCooldown <= 0) {
            // Get a list of players who are looking at this network's item list.
            List<ServerPlayer> playerList = level.getPlayers(player -> player.containerMenu instanceof RequestMenu menu && menu.getNetworkPos().equals(this.getPos()));
            if (!playerList.isEmpty()) {
                // Send each player the updated item list.
                ClientBoundItemListPayload toSend = this.requestItemList(this.pos);
                for (ServerPlayer player : playerList) {
                    Services.LOADER_SERVICE.sendToClient(player, toSend);
                }
            }
            // Let stocking pipes know that there might be new items available.
            for (StockingPipeEntity stockingPipe : this.stockingPipes) {
                stockingPipe.updateCache();
            }
            // Reset the cache cooldown.
            this.cacheChanged = false;
            this.cacheCooldown = DEFAULT_COOLDOWN;
        } else if (this.cacheCooldown > 0) {
            this.cacheCooldown--;
        }
        // Remove timed-out item requests.
        this.getRequestedItems().removeIf(requestedItem -> {
            if (requestedItem.timedOut()) {
                // Inform the player their request timed out.
                requestedItem.sendMessage(level, Component.translatable("chat." + ClassicPipes.MOD_ID + ".timed_out", requestedItem.getAmountRemaining(), requestedItem.getStack().getItemName()).withStyle(ChatFormatting.RED));
                // Drop items stuck waiting in crafting pipes.
                for (RecipePipeEntity craftingPipe : this.recipePipes) {
                    if (requestedItem.matches(craftingPipe.getResult(), true)) {
                        craftingPipe.dropHeldItems(level, craftingPipe.getBlockPos());
                    }
                }
                return true;
            }
            return false;
        });
    }

    /**
     * Clear all requests.
     * @param level The current level.
     */
    public void resetRequests(ServerLevel level) {
        this.requestedItems.clear();
        for (RecipePipeEntity craftingPipe : this.recipePipes) {
            craftingPipe.dropHeldItems(level, craftingPipe.getBlockPos());
        }
    }

    public Set<RoutingPipeEntity> getRoutingPipes() {
        return this.routingPipes;
    }

    public Set<NetworkedPipeEntity> getDefaultRoutes() {
        return this.defaultRoutes;
    }

    public Set<StockingPipeEntity> getStockingPipes() {
        return this.stockingPipes;
    }

    public Set<MatchingPipe> getMatchingPipes() {
        return this.matchingPipes;
    }

    public BlockPos getPos() {
        return this.pos;
    }

    /**
     * Register a pipe with the network.
     * @param pipe The pipe to register.
     */
    public void addPipe(NetworkedPipeEntity pipe) {
        if (pipe.isDefaultRoute()) {
            this.defaultRoutes.add(pipe);
        }
        if (pipe instanceof RoutingPipeEntity routingPipe) {
            this.routingPipes.add(routingPipe);
        }
        if (pipe instanceof ProviderPipe providerPipe) {
            this.providerPipes.add(providerPipe);
        }
        if (pipe instanceof StockingPipeEntity stockingPipe) {
            this.stockingPipes.add(stockingPipe);
        }
        if (pipe instanceof MatchingPipe matchingPipe) {
            this.matchingPipes.add(matchingPipe);
        }
        if (pipe instanceof RecipePipeEntity recipePipe) {
            this.recipePipes.add(recipePipe);
        }
    }

    /**
     * De-register a pipe from the network.
     * @param level The current level.
     * @param pipe The pipe to remove.
     */
    public void removePipe(ServerLevel level, NetworkedPipeEntity pipe) {
        if (pipe.isDefaultRoute()) {
            this.defaultRoutes.remove(pipe);
        }
        if (pipe instanceof RoutingPipeEntity routingPipe) {
            this.routingPipes.remove(routingPipe);
        }
        if (pipe instanceof ProviderPipe providerPipe) {
            this.providerPipes.remove(providerPipe);
        }
        if (pipe instanceof StockingPipeEntity stockingPipe) {
            this.stockingPipes.remove(stockingPipe);
        }
        if (pipe instanceof MatchingPipe matchingPipe) {
            this.matchingPipes.remove(matchingPipe);
        }
        if (pipe instanceof RecipePipeEntity recipePipe) {
            this.recipePipes.remove(recipePipe);
        }
        // Remove requested items that were due for this pipe.
        this.requestedItems.removeIf(requestedItem -> {
            if (requestedItem.getDestination().equals(pipe.getBlockPos())) {
                requestedItem.sendMessage(level, Component.translatable("chat." + ClassicPipes.MOD_ID + ".destination_removed", requestedItem.getAmountRemaining(), requestedItem.getStack().getItemName(), pipe.getBlockPos().toShortString()).withStyle(ChatFormatting.RED));
                return true;
            }
            return false;
        });
    }

    /**
     * @param requestPos The position of the pipe where the player has the menu open.
     * @return A payload containing the items that can be retrieved or crafted by the network.
     */
    public ClientBoundItemListPayload requestItemList(BlockPos requestPos) {
        // List of items that can be immediately retrieved from containers attached to the network.
        List<ItemStack> existingItems = new ArrayList<>();
        for (ProviderPipe providerPipe : this.providerPipes) {
            for (ItemStack stack : providerPipe.getCache()) {
                boolean alreadyThere = false;
                for (ItemStack inStack : existingItems) {
                    if (ItemStack.isSameItemSameComponents(stack, inStack)) {
                        inStack.grow(Math.min(Integer.MAX_VALUE - inStack.getCount(), stack.getCount()));
                        alreadyThere = true;
                        break;
                    }
                }
                if (!alreadyThere) {
                    existingItems.add(stack.copy());
                }
            }
        }
        // List of items that can potentially be crafted by the network.
        List<ItemStack> craftableItems = new ArrayList<>();
        for (RecipePipeEntity recipePipe : this.recipePipes) {
            ItemStack result = recipePipe.getResult();
            if (!result.isEmpty()) {
                boolean matched = false;
                for (ItemStack alreadyCraftable : craftableItems) {
                    if (ItemStack.isSameItemSameComponents(alreadyCraftable, result)) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    craftableItems.add(result.copyWithCount(1));
                }
            }
        }
        return new ClientBoundItemListPayload(existingItems, craftableItems, this.sortingMode, this.pos, requestPos);
    }

    /**
     * Inform the network that its cache of available items needs updating.
     */
    public void cacheUpdated() {
        this.cacheChanged = true;
    }

    public void setSortingMode(SortingMode sortingMode) {
        this.sortingMode = sortingMode;
    }

    public SortingMode getSortingMode() {
        return this.sortingMode;
    }

    public List<RequestedItem> getRequestedItems() {
        return this.requestedItems;
    }

    public void removeRequestedItem(RequestedItem requestedItem) {
        this.requestedItems.remove(requestedItem);
    }

    public void addRequestedItem(RequestedItem requestedItem) {
        this.requestedItems.add(requestedItem);
    }
}
