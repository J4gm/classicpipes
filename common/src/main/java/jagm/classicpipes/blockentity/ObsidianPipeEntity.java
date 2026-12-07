package jagm.classicpipes.blockentity;

import jagm.classicpipes.ClassicPipes;
import jagm.classicpipes.util.ItemInPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

/** Item pipe that deletes items. */
public class ObsidianPipeEntity extends ItemPipeEntity {

    public ObsidianPipeEntity(BlockPos pos, BlockState state) {
        super(ClassicPipes.OBSIDIAN_PIPE_ENTITY, pos, state);
    }

    @Override
    public void routeItem(BlockState state, ItemInPipe item) {
        item.setEjecting(true);
    }

    @Override
    public void eject(ServerLevel level, BlockPos pos, ItemInPipe item) {
        level.playSound(null, pos, ClassicPipes.OBSIDIAN_PIPE_DESTROY_ITEM, SoundSource.BLOCKS, 0.25F, 4.0F);
        for (int i = 0; i < 4; i++) {
            // Item smashing particle effect.
            level.sendParticles(
                    new ItemParticleOption(ParticleTypes.ITEM, item.getStack().getItem()),
                    pos.getX() + 0.5F,
                    pos.getY() + 0.5F,
                    pos.getZ() + 0.5F,
                    1,
                    level.getRandom().nextGaussian() * 0.15,
                    level.getRandom().nextDouble() * 0.2,
                    level.getRandom().nextGaussian() * 0.15,
                    0.1F
            );
        }
        // No actual handling of the item, so the item just disappears.
    }

    @Override
    protected boolean canJoinNetwork() {
        return false;
    }

    @Override
    public short getTargetSpeed() {
        return ItemInPipe.DEFAULT_SPEED;
    }

    @Override
    public short getAcceleration() {
        return ItemInPipe.DEFAULT_ACCELERATION;
    }

}
