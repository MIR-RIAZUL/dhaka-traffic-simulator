package edu.uiu.aoop.traffic.state;

/** State pattern interface governing vehicle movement eligibility and state transitions. */
public interface VehicleState {

    VehicleStateType getType();

    boolean canMove();
}
