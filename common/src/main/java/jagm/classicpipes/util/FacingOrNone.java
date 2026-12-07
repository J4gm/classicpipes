package jagm.classicpipes.util;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Enumeration of the six possible facing directions plus a state in which there is no specified direction. */
public enum FacingOrNone implements StringRepresentable {

    NORTH("north", Direction.NORTH),
    EAST("east", Direction.EAST),
    SOUTH("south", Direction.SOUTH),
    WEST("west", Direction.WEST),
    UP("up", Direction.UP),
    DOWN("down", Direction.DOWN),
    NONE("none", null);

    /** Block property holding a FacingOrNone value. */
    public static final EnumProperty<FacingOrNone> BLOCK_PROPERTY = EnumProperty.create("facing", FacingOrNone.class, FacingOrNone.values());

    private final String name;
    private final Direction direction;

    FacingOrNone(String name, Direction direction) {
        this.name = name;
        this.direction = direction;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    public Direction getDirection() {
        return direction;
    }

    /**
     * @param direction A direction.
     * @return The FacingOrNone value associated with the given direction.
     */
    public static FacingOrNone with(Direction direction) {
        return switch (direction) {
            case Direction.NORTH -> NORTH;
            case Direction.EAST -> EAST;
            case Direction.SOUTH -> SOUTH;
            case Direction.WEST -> WEST;
            case Direction.UP -> UP;
            case Direction.DOWN -> DOWN;
        };
    }

}
