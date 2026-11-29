package edu.uiu.aoop.traffic.state;

/** Vehicle state when stopped at a red signal or queued behind another vehicle. */
public final class WaitingState implements VehicleState {

    public static final WaitingState INSTANCE = new WaitingState();

    @Override
    public VehicleStateType getType() {
        return VehicleStateType.WAITING;
    }

    @Override
    public boolean canMove() {
        return false;
    }
}
