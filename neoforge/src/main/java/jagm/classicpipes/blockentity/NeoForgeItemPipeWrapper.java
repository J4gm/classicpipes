package jagm.classicpipes.blockentity;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Wrapper for making item pipes into NeoForge item handlers. */
public class NeoForgeItemPipeWrapper extends SnapshotJournal<ItemStack> implements ResourceHandler<ItemResource> {

    private final ItemPipeEntity pipe;
    private final Direction side;

    private ItemStack itemToInsert;

    public NeoForgeItemPipeWrapper(ItemPipeEntity pipe, Direction side) {
        this.pipe = pipe;
        this.side = side;
        this.itemToInsert = ItemStack.EMPTY;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public ItemResource getResource(int slot) {
        return ItemResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int slot) {
        return 0;
    }

    @Override
    public long getCapacityAsLong(int slot, ItemResource itemResource) {
        return 64;
    }

    @Override
    public boolean isValid(int slot, ItemResource itemResource) {
        return this.side != null && this.pipe.isPipeConnected(this.pipe.getBlockState(), this.side);
    }

    @Override
    public int insert(int slot, ItemResource itemResource, int amount, TransactionContext transaction) {
        if (this.isValid(slot, itemResource)) {
            int amountToInsert = Math.min(amount, 64);
            this.updateSnapshots(transaction);
            this.itemToInsert = itemResource.toStack(amountToInsert);
            return amountToInsert;
        }
        return 0;
    }

    @Override
    public int extract(int slot, ItemResource itemResource, int amount, TransactionContext transaction) {
        return 0;
    }

    @Override
    protected ItemStack createSnapshot() {
        return this.itemToInsert.copy();
    }

    @Override
    protected void revertToSnapshot(ItemStack stack) {
        this.itemToInsert = stack;
    }

    @Override
    protected void onRootCommit(ItemStack originalState) {
        if (!this.itemToInsert.isEmpty()) {
            this.pipe.setItem(this.side, this.itemToInsert);
        }
    }

}
