package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.state.BrokenDownState;
import edu.uiu.aoop.traffic.state.MovingState;
import edu.uiu.aoop.traffic.state.ParkedState;
import edu.uiu.aoop.traffic.state.VehicleState;
import edu.uiu.aoop.traffic.state.WaitingState;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;
import java.util.Random;

/** Abstract base class for all vehicles in the Dhaka heterogeneous traffic simulation. */
public abstract class Vehicle {

    protected static final double STOP_LINE_BUFFER_METERS = 12.0;

    private final String id;
    private final VehicleType type;
    private final double length;
    private final double width;
    private final double maxSpeed;
    private final double maxAcceleration;
    private final DriverStyleStrategy driverStyle;
    private final List<String> route;

    private int routeIndex;
    private String currentRoadId;
    private int lane;
    private double positionAlongRoad;
    private double speed;
    private double acceleration;
    private VehicleState state;
    private double x;
    private double y;
    private double heading;
    private double stateTimerSeconds;
    private double totalTravelSeconds;
    private double totalWaitSeconds;

    protected Vehicle(
            String id,
            VehicleType type,
            double length,
            double width,
            double maxSpeedKmh,
            double maxAcceleration,
            DriverStyleStrategy driverStyle,
            List<String> route,
            int initialLane) {
        this.id = id;
        this.type = type;
        this.length = length;
        this.width = width;
        this.maxSpeed = maxSpeedKmh / 3.6;
        this.maxAcceleration = maxAcceleration;
        this.driverStyle = driverStyle;
        this.route = List.copyOf(route);
        this.routeIndex = 0;
        this.currentRoadId = this.route.get(0);
        this.lane = Math.max(0, initialLane);
        this.positionAlongRoad = 0.0;
        this.speed = 0.0;
        this.acceleration = 0.0;
        this.state = MovingState.INSTANCE;
    }

    /** Advances the vehicle along its current road for one time step using car-following and signal rules. */
    public void move(double dt, Road currentRoad, Vehicle ahead, boolean signalRed, Random random) {
        move(dt, currentRoad, ahead, signalRed, 1.0, 1.0, random);
    }

    /** Advances the vehicle with optional environmental speed and braking multipliers. */
    public void move(
            double dt,
            Road currentRoad,
            Vehicle ahead,
            boolean signalRed,
            double roadSpeedMultiplier,
            double brakingFactor,
            Random random) {
        totalTravelSeconds += dt;
        if (state == BrokenDownState.INSTANCE || state == ParkedState.INSTANCE) {
            totalWaitSeconds += dt;
            stateTimerSeconds -= dt;
            if (stateTimerSeconds <= 0) {
                state = MovingState.INSTANCE;
            } else {
                speed = 0.0;
                acceleration = 0.0;
                return;
            }
        }

        double roadLimitMps = (currentRoad.getSpeedLimitKmh() / 3.6) * roadSpeedMultiplier;
        double targetSpeed = Math.min(maxSpeed * roadSpeedMultiplier, roadLimitMps);
        double stopLinePos = Math.max(0.0, currentRoad.getLengthMeters() - STOP_LINE_BUFFER_METERS);

        boolean mustStopForSignal = signalRed
                && positionAlongRoad <= stopLinePos + 1.5
                && stopLinePos - positionAlongRoad <= 45.0
                && random.nextDouble() <= driverStyle.getRedLightComplianceProbability();

        double minGap = canFilterThroughGaps()
                ? Math.max(0.6, driverStyle.getFollowingDistanceMeters() * 0.5)
                : driverStyle.getFollowingDistanceMeters();

        double gapToAhead = Double.POSITIVE_INFINITY;
        if (ahead != null) {
            gapToAhead = (ahead.getPositionAlongRoad() - ahead.getLength()) - positionAlongRoad;
        }

        double desiredSpeed = targetSpeed;
        if (mustStopForSignal) {
            double distToStop = Math.max(0.0, stopLinePos - positionAlongRoad);
            if (distToStop <= 1.2) {
                desiredSpeed = 0.0;
            } else {
                desiredSpeed = Math.min(desiredSpeed, Math.sqrt(2.0 * maxAcceleration * distToStop) * 0.85);
            }
        }

        if (gapToAhead < minGap + 18.0) {
            double available = Math.max(0.0, gapToAhead - minGap);
            if (available <= 0.3) {
                desiredSpeed = 0.0;
            } else {
                double safeSpeed = Math.sqrt(2.0 * maxAcceleration * available);
                desiredSpeed = Math.min(desiredSpeed, safeSpeed);
                if (ahead != null && available < 4.0) {
                    desiredSpeed = Math.min(desiredSpeed, Math.max(0.0, ahead.getSpeed()));
                }
            }
        }

        double accelLimit = maxAcceleration * driverStyle.getAccelerationFactor();
        double decelLimit = Math.max(3.5, maxAcceleration * 2.2) * brakingFactor;

        if (desiredSpeed > speed) {
            acceleration = Math.min(accelLimit, (desiredSpeed - speed) / Math.max(dt, 1e-3));
        } else {
            acceleration = -Math.min(decelLimit, (speed - desiredSpeed) / Math.max(dt, 1e-3));
        }

        speed = Math.max(0.0, Math.min(targetSpeed, speed + acceleration * dt));
        positionAlongRoad += speed * dt;

        if (speed < 0.15 && (mustStopForSignal || gapToAhead <= minGap + 1.0)) {
            state = WaitingState.INSTANCE;
            totalWaitSeconds += dt;
        } else {
            state = MovingState.INSTANCE;
        }
    }

    /** Yields to an approaching ambulance by slowing and shifting to an adjacent lane if available. */
    public void yieldForAmbulance(Road currentRoad, boolean canChangeLeft, boolean canChangeRight) {
        speed = Math.min(speed, 2.0);
        if (canChangeRight && lane < currentRoad.getLanes() - 1) {
            lane++;
        } else if (canChangeLeft && lane > 0) {
            lane--;
        }
    }

    /** Forces a timed breakdown stop (used by BrokenDownBusScenario). */
    public void triggerBreakdown(double durationSeconds) {
        startTimedStop(BrokenDownState.INSTANCE, durationSeconds);
    }

    public double getTotalTravelSeconds() {
        return totalTravelSeconds;
    }

    public double getTotalWaitSeconds() {
        return totalWaitSeconds;
    }

    /** Attempts a lane change or gap-filtering maneuver when blocked by a slower vehicle ahead. */
    public boolean overtake(Road currentRoad, boolean canChangeLeft, boolean canChangeRight, Random random) {
        if (!state.canMove() && state != WaitingState.INSTANCE) {
            return false;
        }
        if (currentRoad.getLanes() <= 1) {
            return false;
        }
        double prob = canFilterThroughGaps()
                ? Math.min(0.95, driverStyle.getOvertakeProbability() * 1.4)
                : driverStyle.getOvertakeProbability();
        if (random.nextDouble() > prob) {
            return false;
        }
        if (canChangeLeft && lane > 0) {
            lane--;
            return true;
        }
        if (canChangeRight && lane < currentRoad.getLanes() - 1) {
            lane++;
            return true;
        }
        return false;
    }

    /** Adjusts speed or triggers brief breakdown/frictional slowdown under heavy queue density. */
    public void reactToJam(double queueDensity) {
        if (queueDensity > 0.75 && state == MovingState.INSTANCE) {
            speed *= 0.85;
        }
    }

    /** Whether this vehicle class can filter laterally through narrow gaps in Dhaka mixed traffic. */
    public boolean canFilterThroughGaps() {
        return false;
    }

    /** Advances to the next road in the route; returns false if the vehicle has finished its route. */
    public boolean advanceToNextRoad(Road nextRoad) {
        if (routeIndex + 1 >= route.size()) {
            return false;
        }
        routeIndex++;
        currentRoadId = route.get(routeIndex);
        positionAlongRoad = 0.0;
        lane = Math.min(lane, Math.max(0, nextRoad.getLanes() - 1));
        return true;
    }

    /** Updates planar (x, y) meters and heading from the current road's endpoints and lane offset. */
    public void updateSpatialPosition(Node fromNode, Node toNode, Road road) {
        double dx = toNode.getX() - fromNode.getX();
        double dy = toNode.getY() - fromNode.getY();
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) {
            this.x = fromNode.getX();
            this.y = fromNode.getY();
            return;
        }
        double ratio = Math.max(0.0, Math.min(1.0, positionAlongRoad / Math.max(road.getLengthMeters(), 1e-6)));
        this.heading = Math.atan2(dy, dx);

        // Left-hand traffic carriageway offset + lane offset perpendicular to direction vector.
        double laneWidthMeters = 3.2;
        double carriagewayCenterOffset = road.isOneWay() ? (road.getLanes() * laneWidthMeters * 0.62) : 0.0;
        double laneOffset = (lane - (road.getLanes() - 1) / 2.0) * laneWidthMeters;
        double totalPerp = carriagewayCenterOffset + laneOffset;
        double nx = dy / len;
        double ny = -dx / len;

        this.x = fromNode.getX() + dx * ratio + nx * totalPerp;
        this.y = fromNode.getY() + dy * ratio + ny * totalPerp;
    }

    protected void startTimedStop(VehicleState stopState, double durationSeconds) {
        this.state = stopState;
        this.stateTimerSeconds = durationSeconds;
        this.speed = 0.0;
        this.acceleration = 0.0;
    }

    public String getId() {
        return id;
    }

    public VehicleType getType() {
        return type;
    }

    public double getLength() {
        return length;
    }

    public double getWidth() {
        return width;
    }

    public double getMaxSpeed() {
        return maxSpeed;
    }

    public double getMaxAcceleration() {
        return maxAcceleration;
    }

    public DriverStyleStrategy getDriverStyle() {
        return driverStyle;
    }

    public List<String> getRoute() {
        return route;
    }

    public String getCurrentRoadId() {
        return currentRoadId;
    }

    public int getLane() {
        return lane;
    }

    public double getPositionAlongRoad() {
        return positionAlongRoad;
    }

    public double getSpeed() {
        return speed;
    }

    public double getAcceleration() {
        return acceleration;
    }

    public VehicleState getState() {
        return state;
    }

    public void setState(VehicleState state) {
        this.state = state;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getHeading() {
        return heading;
    }
}
