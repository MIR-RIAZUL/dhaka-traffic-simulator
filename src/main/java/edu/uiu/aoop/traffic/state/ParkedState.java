package edu.uiu.aoop.traffic.state;

/** Vehicle state when stopped briefly curbside (e.g., bus passenger boarding/alighting). */
public final class ParkedState implements VehicleState {

    public static final ParkedState INSTANCE = new ParkedState();

    @Override
    public VehicleStateType getType() {
        return VehicleStateType.PARKED;
    }

    @Override
    public boolean canMove() {
        return false;
    }
}
