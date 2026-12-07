package jagm.classicpipes.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;

/** Object for holding information about a fluid packet travelling through a fluid pipe. A description of the fluid itself is stored separately. */
public class FluidInPipe {

    public static final Codec<FluidInPipe> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.INT.fieldOf("amount").orElse(0).forGetter(FluidInPipe::getAmount),
                    Codec.SHORT.fieldOf("speed").orElse((short) 0).forGetter(FluidInPipe::getSpeed),
                    Codec.SHORT.fieldOf("progress").orElse((short) 0).forGetter(FluidInPipe::getProgress),
                    Codec.BYTE.fieldOf("from_direction").orElse((byte) 0).forGetter(fluidPacket -> (byte) fluidPacket.getFromDirection().get3DDataValue()),
                    Codec.BYTE.fieldOf("target_direction").orElse((byte) 0).forGetter(fluidPacket -> (byte) fluidPacket.getTargetDirection().get3DDataValue()),
                    Codec.SHORT.fieldOf("age").orElse((short) 0).forGetter(FluidInPipe::getAge)
            ).apply(instance, FluidInPipe::new)
    );

    private int amount;
    private short speed;
    private short progress;
    private Direction fromDirection;
    private Direction targetDirection;
    private short age;

    public FluidInPipe(int amount, short speed, short progress, Direction fromDirection, Direction targetDirection, short age) {
        this.amount = amount;
        this.speed = speed;
        this.progress = progress;
        this.fromDirection = fromDirection;
        this.targetDirection = targetDirection;
        this.age = age;
    }

    public FluidInPipe(int amount, short speed, short progress, byte fromDirection, byte targetDirection, short age) {
        this(amount, speed, progress, Direction.from3DDataValue(fromDirection), Direction.from3DDataValue(targetDirection), age);
    }

    /**
     * Move this fluid packet the distance it should travel in one tick, and increase its age.
     * @param targetSpeed The speed towards which this packet is accelerating or decelerating.
     * @param acceleration The acceleration or deceleration of this packet.
     */
    public void move(short targetSpeed, short acceleration) {
        if (this.speed < targetSpeed) {
            this.speed = (short) Math.min(this.speed + acceleration, Math.min(targetSpeed, ItemInPipe.SPEED_LIMIT));
        } else if (this.speed > targetSpeed) {
            this.speed = (short) Math.max(this.speed - acceleration, Math.max(targetSpeed, 1));
        }
        this.progress += this.speed;
        this.age++;
    }

    /**
     * Reset the progress and direction of the packet, accounting for excess distance covered.
     * @param direction The direction from which the packet should now be travelling.
     */
    public void resetProgress(Direction direction) {
        this.progress -= ItemInPipe.PIPE_LENGTH;
        this.fromDirection = direction;
        // Target direction recalculated later.
        this.targetDirection = direction;
    }

    /**
     * @param amount An amount of fluid.
     * @return A copy of this packet with the given amount of fluid in millibuckets.
     */
    public FluidInPipe copyWithAmount(int amount) {
        return new FluidInPipe(amount, this.speed, this.progress, this.fromDirection, this.targetDirection, this.age);
    }

    public int getAmount() {
        return this.amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    public short getSpeed() {
        return this.speed;
    }

    public short getProgress() {
        return this.progress;
    }

    public Direction getFromDirection() {
        return this.fromDirection;
    }

    public Direction getTargetDirection() {
        return this.targetDirection;
    }

    public void setTargetDirection(Direction targetDirection) {
        this.targetDirection = targetDirection;
    }

    public short getAge() {
        return this.age;
    }

}
