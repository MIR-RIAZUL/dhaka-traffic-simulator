package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.observer.MetricsCollector;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.state.BrokenDownState;
import edu.uiu.aoop.traffic.state.MovingState;
import edu.uiu.aoop.traffic.state.ParkedState;
import edu.uiu.aoop.traffic.state.VehicleState;
import edu.uiu.aoop.traffic.state.WaitingState;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import edu.uiu.aoop.traffic.strategy.IdmModel;
import edu.uiu.aoop.traffic.strategy.IdmParams;
import java.util.List;
import java.util.Random;

/** Abstract base class for all vehicles in the Dhaka heterogeneous traffic simulation. */
public abstract class Vehicle {

    public static final double LANE_WIDTH_METERS = 3.0;
    protected static final double STOP_LINE_BUFFER_METERS = 22.0;
    private static final double LATERAL_CLEARANCE_METERS = 0.55;
    private static final double LONGITUDINAL_CLEARANCE_METERS = 0.35;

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
    private double lateralOffsetMeters;
    private boolean lateralInitialized;
    private double approachStopLinePos = Double.NaN;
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
    private double lateralDriftMeters;
    private String decidedSignalRoadId = "";
    private boolean decidedRunRedLight = false;
    private String lastBusStopRoadId = "";
    private String lastInformalStopRoadId = "";
    private String redViolationRecordedRoadId = "";
    private double nearMissCooldown = 0.0;
    private double hardBrakeCooldown = 0.0;
    private double squeezeCooldown = 0.0;
    private double blockCooldown = 0.0;
    private double redRunCooldown = 0.0;
    private boolean wasNearMiss = false;
    private boolean wasHardBrake = false;
    private boolean wasSqueezing = false;
    private boolean wasBlockedBox = false;
    private double rearX;
    private double rearY;
    private double prevPathX;
    private double prevPathY;
    private boolean bicycleInitialized;
    private String indicator = "NONE";
    private double turningSpeedCapMps = Double.POSITIVE_INFINITY;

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
        move(dt, currentRoad, ahead, signalRed, 1.0, 1.0, new ChaosProfile(50), random);
    }

    /** Advances the vehicle with environmental multipliers and default chaos profile. */
    public void move(
            double dt,
            Road currentRoad,
            Vehicle ahead,
            boolean signalRed,
            double roadSpeedMultiplier,
            double brakingFactor,
            Random random) {
        move(dt, currentRoad, ahead, signalRed, roadSpeedMultiplier, brakingFactor, new ChaosProfile(50), random);
    }

    /** Advances the vehicle with environmental multipliers and Dhaka chaos profile (legacy delegate to IDM). */
    public void move(
            double dt,
            Road currentRoad,
            Vehicle ahead,
            boolean signalRed,
            double roadSpeedMultiplier,
            double brakingFactor,
            ChaosProfile chaos,
            Random random) {
        List<Vehicle> neighbours = ahead != null ? List.of(ahead) : List.of();
        SignalPhase phase = signalRed ? SignalPhase.RED : SignalPhase.GREEN;
        moveWithIdm(
                dt,
                currentRoad,
                neighbours,
                phase,
                true,
                Double.POSITIVE_INFINITY,
                0.0,
                roadSpeedMultiplier,
                1.0,
                brakingFactor,
                chaos,
                random);
    }

    /**
     * Advances the vehicle using the Intelligent Driver Model (IDM), continuous lateral gap filtering,
     * yellow-light dilemma / red-light running, pedestrian yielding, encroachment narrowing, and a strict
     * no-overlap bounding-box invariant.
     */
    public void moveWithIdm(
            double dt,
            Road currentRoad,
            List<Vehicle> sameRoadVehicles,
            SignalPhase signalPhase,
            boolean downstreamClear,
            double pedestrianDistAhead,
            double rightCurbReductionMeters,
            double roadSpeedMultiplier,
            double headwayMultiplier,
            double brakingFactor,
            ChaosProfile chaos,
            Random random) {
        moveWithIdm(
                dt, currentRoad, sameRoadVehicles, signalPhase, downstreamClear,
                pedestrianDistAhead, rightCurbReductionMeters, roadSpeedMultiplier,
                headwayMultiplier, brakingFactor, chaos, random, false, null);
    }

    /**
     * IDM longitudinal car-following + continuous lateral filtering + turning friction + conflict tracking.
     */
    public void moveWithIdm(
            double dt,
            Road currentRoad,
            List<Vehicle> sameRoadVehicles,
            SignalPhase signalPhase,
            boolean downstreamClear,
            double pedestrianDistAhead,
            double rightCurbReductionMeters,
            double roadSpeedMultiplier,
            double headwayMultiplier,
            double brakingFactor,
            ChaosProfile chaos,
            Random random,
            boolean turningApproach,
            MetricsCollector metrics) {
        moveWithIdm(dt, currentRoad, sameRoadVehicles, signalPhase, downstreamClear,
                pedestrianDistAhead, rightCurbReductionMeters, roadSpeedMultiplier,
                headwayMultiplier, brakingFactor, chaos, random, turningApproach, metrics,
                Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
    }

    public void moveWithIdm(
            double dt,
            Road currentRoad,
            List<Vehicle> sameRoadVehicles,
            SignalPhase signalPhase,
            boolean downstreamClear,
            double pedestrianDistAhead,
            double rightCurbReductionMeters,
            double roadSpeedMultiplier,
            double headwayMultiplier,
            double brakingFactor,
            ChaosProfile chaos,
            Random random,
            boolean turningApproach,
            MetricsCollector metrics,
            double crossSegmentGap,
            double crossSegmentSpeed) {
        totalTravelSeconds += dt;
        ensureLateralInitialized(currentRoad);
        nearMissCooldown = Math.max(0.0, nearMissCooldown - dt);
        hardBrakeCooldown = Math.max(0.0, hardBrakeCooldown - dt);
        squeezeCooldown = Math.max(0.0, squeezeCooldown - dt);
        blockCooldown = Math.max(0.0, blockCooldown - dt);
        redRunCooldown = Math.max(0.0, redRunCooldown - dt);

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
        IdmParams idm = IdmModel.effectiveParams(
                type, driverStyle, chaos, roadLimitMps, roadSpeedMultiplier, headwayMultiplier, brakingFactor);

        double halfRoadW = (currentRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        double minLat = -halfRoadW + width / 2.0 + 0.1;
        double maxLat = Math.max(minLat, halfRoadW - rightCurbReductionMeters - width / 2.0 - 0.1);

        // 1. Find closest longitudinal leader overlapping our lateral envelope
        boolean curvedConnLeader = currentRoad.isConnector()
                && (currentRoad.getId().startsWith("C_I2_")
                        || currentRoad.getName() == null
                        || !currentRoad.getName().contains("THROUGH"));
        Vehicle leader = findOverlappingLeader(sameRoadVehicles, lateralOffsetMeters, curvedConnLeader, currentRoad);
        double leaderGap = leader != null
                ? (leader.getPositionAlongRoad() - leader.getLength()) - positionAlongRoad
                : Double.POSITIVE_INFINITY;
        double leaderSpeed = leader != null ? leader.getSpeed() : idm.desiredSpeedMps();

        // 2. Continuous lateral filtering / passing on road links (hold steady on connectors and near boundaries)
        boolean holdLateral = currentRoad.isConnector()
                || (currentRoad.getLengthMeters() - positionAlongRoad < 40.0);
        if (!holdLateral && lateralOffsetMeters > maxLat - 0.05) {
            attemptLateralShift(sameRoadVehicles, -1.5 * dt, minLat, maxLat);
        } else if (!holdLateral && lateralOffsetMeters < minLat + 0.05) {
            attemptLateralShift(sameRoadVehicles, 1.5 * dt, minLat, maxLat);
        } else if (!holdLateral && leader != null && leaderGap < 12.0 && leaderSpeed < idm.desiredSpeedMps() * 0.65) {
            double chaosFactor = chaos.getChaosLevel() / 100.0;
            double maxLatSpeed = (canFilterThroughGaps() || type == VehicleType.AMBULANCE)
                    ? (type == VehicleType.RICKSHAW ? 0.70 : 1.35) // ASSUMPTION: m/s lateral filtering speed
                    : 0.55;
            boolean shouldTry = type == VehicleType.AMBULANCE
                    || (chaosFactor > 0.0 && (canFilterThroughGaps()
                        ? random.nextDouble() < (0.92 * chaosFactor) * (chaos.allowsGapSqueezing() ? 1.0 : driverStyle.getOvertakeProbability())
                        : (currentRoad.getLanes() > 1 && random.nextDouble() < (0.35 * chaosFactor) * driverStyle.getOvertakeProbability())));
            if (shouldTry) {
                double step = maxLatSpeed * dt;
                boolean shifted = attemptLateralShift(sameRoadVehicles, -step, minLat, maxLat)
                        || attemptLateralShift(sameRoadVehicles, step, minLat, maxLat);
                boolean isSqueeze = shifted && leaderGap < 10.0;
                if (isSqueeze && !wasSqueezing && metrics != null && squeezeCooldown <= 0.0) {
                    metrics.recordLateralSqueeze();
                    squeezeCooldown = 3.0;
                }
                wasSqueezing = isSqueeze;
                leader = findOverlappingLeader(sameRoadVehicles, lateralOffsetMeters, curvedConnLeader, currentRoad);
                leaderGap = leader != null
                        ? (leader.getPositionAlongRoad() - leader.getLength()) - positionAlongRoad
                        : Double.POSITIVE_INFINITY;
                leaderSpeed = leader != null ? leader.getSpeed() : idm.desiredSpeedMps();
            }
        } else if (!holdLateral && !canFilterThroughGaps()) {
            // Cars and buses gently re-center toward their lane center when clear (ASSUMPTION)
            double laneCenter = (lane - (currentRoad.getLanes() - 1) / 2.0) * LANE_WIDTH_METERS;
            double clampedCenter = Math.max(minLat, Math.min(maxLat, laneCenter));
            double diff = clampedCenter - lateralOffsetMeters;
            if (Math.abs(diff) > 0.05) {
                double step = Math.signum(diff) * Math.min(Math.abs(diff), 0.45 * dt);
                attemptLateralShift(sameRoadVehicles, step, minLat, maxLat);
            }
        }

        // 3. Signal compliance, yellow-light dilemma, and blocking-the-box prevention
        double stopLinePos = currentRoad.isConnector()
                ? Double.POSITIVE_INFINITY
                : (Double.isFinite(approachStopLinePos)
                        ? Math.max(0.0, Math.min(currentRoad.getLengthMeters(), approachStopLinePos))
                        : Math.max(0.0, currentRoad.getLengthMeters() - 14.0));
        double distToStop = stopLinePos - positionAlongRoad;
        boolean mustStopForSignal = false;

        if (!currentRoad.isConnector() && !currentRoad.getId().equals(decidedSignalRoadId)) {
            decidedSignalRoadId = currentRoad.getId();
            double compliance = Math.max(0.35, driverStyle.getRedLightComplianceProbability() - chaos.getRedLightRunChance());
            decidedRunRedLight = random.nextDouble() > compliance;
        }

        if (!currentRoad.isConnector() && distToStop >= -1.0 && distToStop <= 55.0) {
            if (signalPhase == SignalPhase.RED) {
                mustStopForSignal = !decidedRunRedLight;
            } else if (signalPhase == SignalPhase.YELLOW) {
                double stoppingDist = (speed * speed) / (2.0 * Math.max(1.0, idm.comfortDecelMps2()));
                boolean inDilemmaClear = distToStop < 16.0 && stoppingDist > distToStop && speed > 4.0;
                mustStopForSignal = !inDilemmaClear && !decidedRunRedLight;
            } else if (!downstreamClear && distToStop <= 2.5) {
                // Prevent blocking the box at the stop line unless high-chaos vehicle creeps in
                mustStopForSignal = random.nextDouble() >= chaos.getJunctionBlockChance();
                boolean isBlockedBox = !mustStopForSignal;
                if (isBlockedBox && !wasBlockedBox && metrics != null && blockCooldown <= 0.0) {
                    metrics.recordBlockedJunction();
                    blockCooldown = 3.0;
                }
                wasBlockedBox = isBlockedBox;
            } else {
                wasBlockedBox = false;
            }
        } else {
            wasBlockedBox = false;
        }

        // Near-miss conflict check (TTC < 1.5s, onset + 3s cooldown)
        boolean isNearMiss = leader != null && leaderGap > 0.0 && (speed - leaderSpeed) > 0.5
                && (leaderGap / (speed - leaderSpeed)) < 1.5;
        if (isNearMiss && !wasNearMiss && metrics != null && nearMissCooldown <= 0.0) {
            metrics.recordNearMiss();
            nearMissCooldown = 3.0;
        }
        wasNearMiss = isNearMiss;

        // 4. Effective gap combines physical leader, cross-segment leader, signal stop line, and crossing pedestrians
        double effectiveGap = leaderGap;
        double effectiveDeltaV = speed - leaderSpeed;

        if (crossSegmentGap < effectiveGap) {
            effectiveGap = Math.max(0.05, crossSegmentGap);
            effectiveDeltaV = speed - (Double.isFinite(crossSegmentSpeed) ? crossSegmentSpeed : 0.0);
        }

        if (mustStopForSignal && distToStop >= 0.0 && distToStop < effectiveGap) {
            effectiveGap = Math.max(0.05, distToStop);
            effectiveDeltaV = speed;
        }
        if (pedestrianDistAhead >= 0.0 && pedestrianDistAhead < effectiveGap) {
            effectiveGap = Math.max(0.05, pedestrianDistAhead - 1.0);
            effectiveDeltaV = speed;
        }

        // 5. Compute IDM acceleration and integrate kinematics (with curvature-based turning speed cap)
        double targetDesiredSpeed = idm.desiredSpeedMps();
        if (turningApproach && distToStop >= 0.0 && distToStop <= 24.0) {
            double cap = Double.isFinite(turningSpeedCapMps) ? turningSpeedCapMps : 4.5;
            targetDesiredSpeed = Math.min(targetDesiredSpeed, cap);
        }
        acceleration = IdmModel.computeAcceleration(speed, effectiveDeltaV, effectiveGap, idm);
        boolean isHardBrake = acceleration < -3.0;
        if (isHardBrake && !wasHardBrake && metrics != null && hardBrakeCooldown <= 0.0) {
            metrics.recordHardBraking();
            hardBrakeCooldown = 3.0;
        }
        wasHardBrake = isHardBrake;
        double nextSpeed = Math.max(0.0, Math.min(targetDesiredSpeed, speed + acceleration * dt));
        double prevPos = positionAlongRoad;
        double nextPos = positionAlongRoad + 0.5 * (speed + nextSpeed) * dt;
        if (crossSegmentGap <= 0.6) {
            nextSpeed = Math.min(nextSpeed, Math.max(0.0, crossSegmentSpeed));
            double maxAdv = Math.max(0.0, crossSegmentGap - 0.2);
            if (nextPos - positionAlongRoad > maxAdv) {
                nextPos = positionAlongRoad + maxAdv;
                nextSpeed = Math.min(nextSpeed, maxAdv / Math.max(1e-4, dt));
            }
        }

        // 6. Strict no-overlap bounding-box invariant guard against all same-road vehicles
        boolean curvedConn = currentRoad.isConnector()
                && (currentRoad.getId().startsWith("C_I2_")
                        || currentRoad.getName() == null
                        || !currentRoad.getName().contains("THROUGH"));
        boolean isRing = "R_I2_RING".equals(currentRoad.getId());
        double ringLen = isRing ? currentRoad.getLengthMeters() : 0.0;
        double step6LonMargin = curvedConn ? 4.2 : 0.45;
        for (Vehicle other : sameRoadVehicles) {
            if (other == this) {
                continue;
            }
            double step6LatMargin = curvedConn
                    ? 10.0
                    : Math.max(0.35, 0.09 * Math.max(length, other.length));
            if (Math.abs(other.lateralOffsetMeters - lateralOffsetMeters) < (width + other.width) * 0.5 + step6LatMargin) {
                double otherPos = other.positionAlongRoad;
                if (isRing && otherPos < positionAlongRoad && (positionAlongRoad - otherPos) > ringLen * 0.5) {
                    otherPos += ringLen;
                }
                if (otherPos > positionAlongRoad
                        || (otherPos == positionAlongRoad && other.id.compareTo(id) > 0)) {
                    double maxAllowedPos = (otherPos - other.length) - step6LonMargin;
                    boolean worldClose = curvedConn
                            && Math.hypot(x - other.x, y - other.y) < (length + other.length) * 0.55 + 0.6;
                    if (nextPos > maxAllowedPos || worldClose) {
                        nextPos = worldClose ? positionAlongRoad : Math.max(positionAlongRoad, maxAllowedPos);
                        nextSpeed = Math.min(nextSpeed, Math.max(0.0, other.speed));
                        if (nextPos <= positionAlongRoad + 0.01) {
                            nextSpeed = 0.0;
                            acceleration = Math.min(acceleration, -1.0);
                        }
                    }
                }
            }
        }

        // 6b. Cross-segment invariant guard so front bumper never penetrates a leader across a junction boundary
        if (Double.isFinite(crossSegmentGap)) {
            double maxCrossPos = positionAlongRoad + crossSegmentGap - 0.30;
            if (nextPos > maxCrossPos) {
                nextPos = Math.max(positionAlongRoad, maxCrossPos);
                nextSpeed = Math.min(nextSpeed, Math.max(0.0, Double.isFinite(crossSegmentSpeed) ? crossSegmentSpeed : 0.0));
                if (nextPos <= positionAlongRoad + 0.01) {
                    nextSpeed = 0.0;
                    acceleration = Math.min(acceleration, -1.0);
                }
            }
        }

        speed = nextSpeed;
        positionAlongRoad = nextPos;
        if (decidedRunRedLight && signalPhase == SignalPhase.RED
                && prevPos < stopLinePos && positionAlongRoad >= stopLinePos
                && !currentRoad.getId().equals(redViolationRecordedRoadId)) {
            redViolationRecordedRoadId = currentRoad.getId();
            if (metrics != null && redRunCooldown <= 0.0) {
                metrics.recordRedLightViolation();
                redRunCooldown = 3.0;
            }
        }
        lane = Math.max(0, Math.min(currentRoad.getLanes() - 1,
                (int) Math.floor((lateralOffsetMeters + halfRoadW) / LANE_WIDTH_METERS)));

        if (speed < 0.15 && (mustStopForSignal || effectiveGap <= idm.minGapMeters() + 1.2)) {
            state = WaitingState.INSTANCE;
            totalWaitSeconds += dt;
        } else {
            state = MovingState.INSTANCE;
        }
    }

    private Vehicle findOverlappingLeader(
            List<Vehicle> sameRoadVehicles, double lat, boolean isConnector, Road currentRoad) {
        Vehicle best = null;
        double bestPos = Double.POSITIVE_INFINITY;
        boolean isRing = currentRoad != null && "R_I2_RING".equals(currentRoad.getId());
        double ringLen = isRing ? currentRoad.getLengthMeters() : 0.0;
        for (Vehicle other : sameRoadVehicles) {
            if (other == this) {
                continue;
            }
            double otherPos = other.positionAlongRoad;
            if (isRing && otherPos <= positionAlongRoad && (positionAlongRoad - otherPos) > ringLen * 0.5) {
                otherPos += ringLen;
            }
            if (otherPos <= positionAlongRoad) {
                continue;
            }
            double latMargin = isConnector
                    ? 10.0
                    : LATERAL_CLEARANCE_METERS;
            double latDist = Math.abs(other.lateralOffsetMeters - lat);
            if (latDist < (width + other.width) * 0.5 + latMargin) {
                if (otherPos < bestPos) {
                    bestPos = otherPos;
                    best = other;
                }
            }
        }
        return best;
    }

    private boolean attemptLateralShift(
            List<Vehicle> sameRoadVehicles, double deltaLat, double minLat, double maxLat) {
        double targetLat = lateralOffsetMeters + deltaLat;
        double candidateLat;
        if (lateralOffsetMeters > maxLat && deltaLat < 0) {
            candidateLat = Math.max(maxLat, targetLat);
        } else if (lateralOffsetMeters < minLat && deltaLat > 0) {
            candidateLat = Math.min(minLat, targetLat);
        } else {
            candidateLat = Math.max(minLat, Math.min(maxLat, targetLat));
        }
        if (Math.abs(candidateLat - lateralOffsetMeters) < 1e-4) {
            return false;
        }
        for (Vehicle other : sameRoadVehicles) {
            if (other == this) {
                continue;
            }
            double latDist = Math.abs(other.lateralOffsetMeters - candidateLat);
            if (latDist < (width + other.width) * 0.5 + LATERAL_CLEARANCE_METERS) {
                boolean lonOverlap = (positionAlongRoad + LONGITUDINAL_CLEARANCE_METERS > other.positionAlongRoad - other.length)
                        && (other.positionAlongRoad + LONGITUDINAL_CLEARANCE_METERS > positionAlongRoad - length);
                if (lonOverlap) {
                    return false;
                }
            }
        }
        lateralOffsetMeters = candidateLat;
        return true;
    }

    public void ensureLateralInitialized(Road road) {
        if (!lateralInitialized && road != null) {
            int clampedLane = Math.max(0, Math.min(road.getLanes() - 1, lane));
            lateralOffsetMeters = (clampedLane - (road.getLanes() - 1) / 2.0) * LANE_WIDTH_METERS;
            lateralInitialized = true;
        }
    }

    public double getLateralOffsetMeters() {
        return lateralOffsetMeters;
    }

    public void setLateralOffsetMeters(double lateralOffsetMeters) {
        this.lateralOffsetMeters = lateralOffsetMeters;
        this.lateralInitialized = true;
    }

    public void setPositionAlongRoad(double positionAlongRoad) {
        this.positionAlongRoad = Math.max(0.0, positionAlongRoad);
    }

    public boolean hasStoppedAtBusZone(String roadId) {
        return roadId.equals(lastBusStopRoadId);
    }

    public void triggerBusDwell(String roadId, double dwellSeconds) {
        this.lastBusStopRoadId = roadId;
        startTimedStop(ParkedState.INSTANCE, dwellSeconds);
    }

    public boolean hasInformalStoppedOnRoad(String roadId) {
        return roadId.equals(lastInformalStopRoadId);
    }

    public void triggerInformalStop(String roadId, double dwellSeconds) {
        this.lastInformalStopRoadId = roadId;
        startTimedStop(ParkedState.INSTANCE, dwellSeconds);
    }

    /** Yields to an approaching ambulance by slowing and shifting laterally toward the curb/adjacent lane without overlapping. */
    public void yieldForAmbulance(Road currentRoad, List<Vehicle> sameRoadVehicles, boolean canChangeLeft, boolean canChangeRight) {
        yieldForAmbulance(currentRoad, sameRoadVehicles, canChangeLeft, canChangeRight, 1.0 / 30.0);
    }

    /** Yields to an approaching ambulance with dt-scaled lateral shift to avoid 1-tick jumps. */
    public void yieldForAmbulance(Road currentRoad, List<Vehicle> sameRoadVehicles, boolean canChangeLeft, boolean canChangeRight, double dt) {
        speed = Math.min(speed, 1.5);
        double halfRoadW = (currentRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        double minLat = -halfRoadW + width / 2.0 + 0.1;
        double maxLat = halfRoadW - width / 2.0 - 0.1;
        double shift = 1.5 * Math.max(0.0, dt);
        if (canChangeRight) {
            attemptLateralShift(sameRoadVehicles, shift, minLat, maxLat);
        } else if (canChangeLeft) {
            attemptLateralShift(sameRoadVehicles, -shift, minLat, maxLat);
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

    /** Smoothly shifts vehicle toward leftmost (LEFT/U_TURN) or rightmost (RIGHT) lane 40-60 m before stop line. */
    public void prepareTurnLane(
            Road currentRoad,
            List<Vehicle> sameRoadVehicles,
            edu.uiu.aoop.traffic.model.JunctionConnector.Movement movement,
            double dt) {
        if (currentRoad.getLanes() <= 1 || movement == edu.uiu.aoop.traffic.model.JunctionConnector.Movement.THROUGH) {
            return;
        }
        double halfRoadW = (currentRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        double minLat = -halfRoadW + width / 2.0 + 0.1;
        double maxLat = Math.max(minLat, halfRoadW - width / 2.0 - 0.1);
        double targetLat = (movement == edu.uiu.aoop.traffic.model.JunctionConnector.Movement.LEFT
                || movement == edu.uiu.aoop.traffic.model.JunctionConnector.Movement.U_TURN)
                ? minLat + 0.35
                : maxLat - 0.35;
        double diff = targetLat - lateralOffsetMeters;
        if (Math.abs(diff) > 0.15) {
            double step = Math.signum(diff) * Math.min(Math.abs(diff), 1.35 * dt);
            attemptLateralShift(sameRoadVehicles, step, minLat, maxLat);
        }
    }

    /** Wheelbase (m) per vehicle type for kinematic bicycle off-tracking (ASSUMPTION). */
    public double getWheelbaseMeters() {
        return switch (type) {
            case BUS -> 5.4;
            case AMBULANCE -> 3.1;
            case CAR -> 2.65;
            case CNG -> 1.95;
            case RICKSHAW -> 1.55;
            case MOTORBIKE -> 1.30;
        };
    }

    /** Front-axle steering limit (rad) per vehicle type (ASSUMPTION: buses wider radius, bikes/rickshaws tighter). */
    public double getMaxSteerRad() {
        return switch (type) {
            case BUS -> 0.52;
            case AMBULANCE -> 0.58;
            case CAR -> 0.62;
            case CNG -> 0.72;
            case RICKSHAW -> 0.78;
            case MOTORBIKE -> 0.82;
        };
    }

    public double getRearX() {
        return bicycleInitialized ? rearX : x;
    }

    public double getRearY() {
        return bicycleInitialized ? rearY : y;
    }

    public String getIndicator() {
        return indicator;
    }

    public void setIndicator(String indicator) {
        this.indicator = indicator == null ? "NONE" : indicator;
    }

    public void setTurningSpeedCapMps(double turningSpeedCapMps) {
        this.turningSpeedCapMps = turningSpeedCapMps;
    }

    /** Smoothly merges lateralOffsetMeters inward when approaching a road with fewer lanes. */
    public void mergeTowardTargetLanes(Road currentRoad, List<Vehicle> sameRoadVehicles, int targetLanes, double dt) {
        if (targetLanes <= 0 || targetLanes >= currentRoad.getLanes()) {
            return;
        }
        double targetHalfW = (targetLanes * LANE_WIDTH_METERS) / 2.0;
        double targetMaxLat = Math.max(0.0, targetHalfW - width / 2.0 - 0.1);
        if (Math.abs(lateralOffsetMeters) <= targetMaxLat) {
            return;
        }
        double curHalfW = (currentRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        double minLat = -curHalfW + width / 2.0 + 0.1;
        double maxLat = curHalfW - width / 2.0 - 0.1;
        double desired = Math.max(-targetMaxLat, Math.min(targetMaxLat, lateralOffsetMeters));
        double diff = desired - lateralOffsetMeters;
        double step = Math.signum(diff) * Math.min(Math.abs(diff), 1.5 * dt);
        attemptLateralShift(sameRoadVehicles, step, minLat, maxLat);
    }

    /** Advances to the next road in the route; returns false if the vehicle has finished its route. */
    public boolean advanceToNextRoad(Road nextRoad) {
        return advanceToNextRoad(nextRoad, 0.0);
    }

    /** Advances to the next road at a specified longitudinal offset (e.g. connector exit setback). */
    public boolean advanceToNextRoad(Road nextRoad, double initialPositionMeters) {
        if (routeIndex + 1 >= route.size()) {
            return false;
        }
        routeIndex++;
        currentRoadId = route.get(routeIndex);
        approachStopLinePos = Double.NaN;
        positionAlongRoad = Math.max(0.0, Math.min(nextRoad.getLengthMeters(), initialPositionMeters));
        double nextHalfW = (nextRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        lane = Math.max(0, Math.min(nextRoad.getLanes() - 1,
                (int) Math.floor((lateralOffsetMeters + nextHalfW) / LANE_WIDTH_METERS)));
        return true;
    }

    /** Updates planar (x, y) meters and heading along the road's polyline shape and lane offset. */
    public void updateSpatialPosition(Node fromNode, Node toNode, Road road) {
        List<edu.uiu.aoop.traffic.model.RoadPoint> pts = road.getShapePoints();
        if (pts.size() < 2) {
            pts = List.of(
                    new edu.uiu.aoop.traffic.model.RoadPoint(fromNode.getX(), fromNode.getY(), fromNode.getLat(), fromNode.getLon()),
                    new edu.uiu.aoop.traffic.model.RoadPoint(toNode.getX(), toNode.getY(), toNode.getLat(), toNode.getLon()));
        }

        double targetDist = Math.min(road.getLengthMeters(), positionAlongRoad - length * 0.5);
        double walked = 0.0;
        int segIdx = Math.max(0, pts.size() - 2);
        double ratio = 1.0;

        if (targetDist < 0.0) {
            segIdx = 0;
            double firstLen = Math.hypot(pts.get(1).x() - pts.get(0).x(), pts.get(1).y() - pts.get(0).y());
            ratio = firstLen > 1e-6 ? targetDist / firstLen : 0.0;
        } else {
            for (int i = 0; i < pts.size() - 1; i++) {
                double ax = pts.get(i).x();
                double ay = pts.get(i).y();
                double bx = pts.get(i + 1).x();
                double by = pts.get(i + 1).y();
                double segLen = Math.hypot(bx - ax, by - ay);
                if (walked + segLen >= targetDist || i == pts.size() - 2) {
                    segIdx = i;
                    ratio = segLen > 1e-6 ? Math.max(0.0, Math.min(1.0, (targetDist - walked) / segLen)) : 0.0;
                    break;
                }
                walked += segLen;
            }
        }

        double segX1 = pts.get(segIdx).x();
        double segY1 = pts.get(segIdx).y();
        double segX2 = pts.get(segIdx + 1).x();
        double segY2 = pts.get(segIdx + 1).y();
        double dx = segX2 - segX1;
        double dy = segY2 - segY1;
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) {
            this.x = segX1;
            this.y = segY1;
            return;
        }

        // Smooth C1-continuous tangent interpolation across polyline vertices (prevents normal-swing teleports at bends)
        double curUx = dx / len;
        double curUy = dy / len;
        double tx1 = curUx;
        double ty1 = curUy;
        if (segIdx > 0) {
            double px = segX1 - pts.get(segIdx - 1).x();
            double py = segY1 - pts.get(segIdx - 1).y();
            double plen = Math.hypot(px, py);
            if (plen > 1e-6) {
                double sx = px / plen + curUx;
                double sy = py / plen + curUy;
                double slen = Math.hypot(sx, sy);
                if (slen > 1e-6) {
                    tx1 = sx / slen;
                    ty1 = sy / slen;
                }
            }
        }
        double tx2 = curUx;
        double ty2 = curUy;
        if (segIdx + 2 < pts.size()) {
            double nx2 = pts.get(segIdx + 2).x() - segX2;
            double ny2 = pts.get(segIdx + 2).y() - segY2;
            double nlen = Math.hypot(nx2, ny2);
            if (nlen > 1e-6) {
                double sx = curUx + nx2 / nlen;
                double sy = curUy + ny2 / nlen;
                double slen = Math.hypot(sx, sy);
                if (slen > 1e-6) {
                    tx2 = sx / slen;
                    ty2 = sy / slen;
                }
            }
        }
        double ratioT = Math.max(0.0, Math.min(1.0, ratio));
        double tx = tx1 * (1.0 - ratioT) + tx2 * ratioT;
        double ty = ty1 * (1.0 - ratioT) + ty2 * ratioT;
        double tlen = Math.hypot(tx, ty);
        if (tlen > 1e-6) {
            tx /= tlen;
            ty /= tlen;
        } else {
            tx = curUx;
            ty = curUy;
        }

        double pathHeading = Math.atan2(ty, tx);
        ensureLateralInitialized(road);
        double laneOffset = lateralOffsetMeters + lateralDriftMeters;
        double nx = ty;
        double ny = -tx;

        double pathX = segX1 + dx * ratio + nx * laneOffset;
        double pathY = segY1 + dy * ratio + ny * laneOffset;

        double wb = getWheelbaseMeters();
        if (!bicycleInitialized) {
            this.heading = pathHeading;
            this.rearX = pathX - Math.cos(pathHeading) * (wb * 0.5);
            this.rearY = pathY - Math.sin(pathHeading) * (wb * 0.5);
            this.prevPathX = pathX;
            this.prevPathY = pathY;
            this.x = pathX;
            this.y = pathY;
            this.bicycleInitialized = true;
            return;
        }

        double dpx = pathX - prevPathX;
        double dpy = pathY - prevPathY;
        double maxDs = Math.max(0.35, speed * 0.05 + 0.25);
        double ds = Math.min(maxDs, Math.max(0.0, dpx * Math.cos(pathHeading) + dpy * Math.sin(pathHeading)));
        this.prevPathX = pathX;
        this.prevPathY = pathY;

        if (ds > 1e-5) {
            double lookahead = Math.max(wb * 1.5, 3.5);
            double frontTargetX = pathX + Math.cos(pathHeading) * lookahead;
            double frontTargetY = pathY + Math.sin(pathHeading) * lookahead;
            double ld = Math.max(1.5, Math.hypot(frontTargetX - rearX, frontTargetY - rearY));
            double alpha = normalizeAngleRad(Math.atan2(frontTargetY - rearY, frontTargetX - rearX) - this.heading);
            double rawSteer = Math.atan2(2.0 * wb * Math.sin(alpha), ld);
            double maxSteer = getMaxSteerRad();
            double steer = Math.max(-maxSteer, Math.min(maxSteer, rawSteer));

            this.rearX += Math.cos(this.heading) * ds;
            this.rearY += Math.sin(this.heading) * ds;
            this.heading = normalizeAngleRad(this.heading + (ds / wb) * Math.tan(steer));
        }

        double midX = this.rearX + Math.cos(this.heading) * (wb * 0.5);
        double midY = this.rearY + Math.sin(this.heading) * (wb * 0.5);
        double err = Math.hypot(pathX - midX, pathY - midY);
        boolean isTurning = Math.abs(normalizeAngleRad(pathHeading - this.heading)) > 0.08;
        double maxOffTrack = isTurning ? 0.85 : 0.10;
        if (err > maxOffTrack) {
            double pull = isTurning ? Math.min(0.25, (err - maxOffTrack) * 0.65) : Math.min(0.25, err - maxOffTrack);
            double uxErr = (pathX - midX) / err;
            double uyErr = (pathY - midY) / err;
            this.rearX += uxErr * pull;
            this.rearY += uyErr * pull;
            midX = this.rearX + Math.cos(this.heading) * (wb * 0.5);
            midY = this.rearY + Math.sin(this.heading) * (wb * 0.5);
        }
        this.x = midX;
        this.y = midY;
    }

    private static double normalizeAngleRad(double a) {
        while (a > Math.PI) a -= 2.0 * Math.PI;
        while (a < -Math.PI) a += 2.0 * Math.PI;
        return a;
    }

    protected void startTimedStop(VehicleState stopState, double durationSeconds) {
        this.state = stopState;
        this.stateTimerSeconds = durationSeconds;
        this.speed = 0.0;
        this.acceleration = 0.0;
    }

    public void setApproachStopLinePos(double approachStopLinePos) {
        this.approachStopLinePos = approachStopLinePos;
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
