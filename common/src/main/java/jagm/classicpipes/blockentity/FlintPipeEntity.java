package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.util.ItemInPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.core.dispenser.EquipmentDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

/** Item pipe that deploys items like a dispenser would. */
public class FlintPipeEntity extends RoundRobinPipeEntity {

    public FlintPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.FLINT_PIPE_ENTITY, pos, state);
    }

    @Override
    public void eject(ServerLevel level, BlockPos pos, ItemInPipe item) {
        // Get the dispenser behaviour for the item.
        DispenseItemBehavior dispenseBehavior = getDispenser(level, item.getStack());
        if (dispenseBehavior == DispenseItemBehavior.NOOP) {
            // Eject normally if the item would not be handled at all by a dispenser.
            super.eject(level, pos, item);
        } else {
            // Create a fake dispenser block entity so its block source can be passed to the dispense method.
            // Could cause modded dispense behaviours to not work if they check the dispenser is valid but so far everything tested has worked.
            BlockState state = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, item.getTargetDirection());
            DispenserBlockEntity fakeDispenser = new DispenserBlockEntity(pos, state);
            BlockSource blockSource = new BlockSource(level, pos, state, fakeDispenser);
            // Dispense the item, returns items left over from the action.
            ItemStack leftover = dispenseBehavior.dispense(blockSource, item.getStack());
            if (!leftover.isEmpty()) {
                // Any leftover items are put back in the pipe and sent back the way they came.
                item.setStack(leftover);
                item.setTargetDirection(item.getFromDirection());
                item.setEjecting(false);
                this.queued.add(item);
            }
        }
    }

    // Get the dispenser behaviour for a given item.
    private static DispenseItemBehavior getDispenser(Level level, ItemStack stack) {
        DispenseItemBehavior defaultBehavior = new DefaultDispenseItemBehavior();
        // Prevent flint pipes from deploying disabled items, e.g. igniting TNT.
        if (!stack.isItemEnabled(level.enabledFeatures())) {
            return defaultBehavior;
        } else {
            // Get the behaviour from the dispenser registry.
            DispenseItemBehavior dispenseBehavior = DispenserBlock.DISPENSER_REGISTRY.get(stack.getItem());
            // Equippables are handled separately from the dispenser registry.
            return Objects.requireNonNullElseGet(dispenseBehavior, () -> stack.has(DataComponents.EQUIPPABLE) ? EquipmentDispenseItemBehavior.INSTANCE : defaultBehavior);
        }
    }

}
