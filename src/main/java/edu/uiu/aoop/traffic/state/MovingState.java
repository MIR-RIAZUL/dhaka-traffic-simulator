package edu.uiu.aoop.traffic.state;

/** Vehicle state when actively accelerating or cruising along a road segment. */
public final class MovingState implements VehicleState {

    public static final MovingState INSTANCE = new MovingState();

    @Override
    public VehicleStateType getType() {
        return VehicleStateType.MOVING;
    }

    @Override
    public boolean canMove() {
        return true;
    }
}
