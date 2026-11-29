package edu.uiu.aoop.traffic.state;

/** Vehicle state when temporarily stalled or broken down on the roadway. */
public final class BrokenDownState implements VehicleState {

    public static final BrokenDownState INSTANCE = new BrokenDownState();

    @Override
    public VehicleStateType getType() {
        return VehicleStateType.BROKEN_DOWN;
    }

    @Override
    public boolean canMove() {
        return false;
    }
}
