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
    protected static final double STOP_LINE_BUFFER_METERS = 12.0;
    private static final double LATERAL_CLEARANCE_METERS = 0.35;
    private static final double LONGITUDINAL_CLEARANCE_METERS = 0.25;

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
    private int preferredSqueezeDir = 0;
    private double blockCooldown = 0.0;
    private double emergencySpeedCapMps = Double.POSITIVE_INFINITY;
    /** Lane centre an ambulance is moving toward to pass a slow leader. */
    private double ambulanceTargetLat = Double.NaN;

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
                headwayMultiplier, brakingFactor, chaos, random, turningApproach, metrics, false);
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
            boolean guardHold) {
        totalTravelSeconds += dt;
        ensureLateralInitialized(currentRoad);
        nearMissCooldown = Math.max(0.0, nearMissCooldown - dt);
        hardBrakeCooldown = Math.max(0.0, hardBrakeCooldown - dt);
        squeezeCooldown = Math.max(0.0, squeezeCooldown - dt);
        blockCooldown = Math.max(0.0, blockCooldown - dt);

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
        lateralOffsetMeters = Math.max(minLat, Math.min(maxLat, lateralOffsetMeters));

        // 1. Find closest longitudinal leader overlapping our lateral envelope
        Vehicle leader = findOverlappingLeader(sameRoadVehicles, lateralOffsetMeters);
        double leaderGap = leader != null
                ? (leader.getPositionAlongRoad() - leader.getLength()) - positionAlongRoad
                : Double.POSITIVE_INFINITY;
        double leaderSpeed = leader != null ? leader.getSpeed() : idm.desiredSpeedMps();

        // 2. Continuous lateral filtering / passing for narrow vehicles (or encroachment avoidance)
        // Never filter sideways while the junction guard holds us: that is
        // how vehicles slid into crossing traffic / across the median.
        // One exception: an ambulance still before its stop line may move
        // sideways within its own approach into a clear side-lane gap
        // (attemptLateralShift refuses any same-road body overlap, and the
        // guard still brakes it longitudinally). Without this, a guard
        // hold near the junction froze it behind a bus forever.
        double distToStopEarly = (currentRoad.getLengthMeters()
                - currentRoad.getStopLineBufferMeters()) - positionAlongRoad;
        boolean ambulanceLaneSeek = type == VehicleType.AMBULANCE && distToStopEarly > 2.0;
        if (guardHold && !ambulanceLaneSeek) {
            // hold lane and brake below
        } else if (lateralOffsetMeters > maxLat - 0.05 && type != VehicleType.AMBULANCE) {
            attemptLateralShift(sameRoadVehicles, -0.8 * dt, minLat, maxLat);
        } else if (leader != null && leaderGap < (type == VehicleType.AMBULANCE ? 50.0 : 12.0)
                && leaderSpeed < idm.desiredSpeedMps()
                        * (type == VehicleType.AMBULANCE ? 0.80 : 0.65)
                && (type == VehicleType.AMBULANCE || signalPhase == SignalPhase.GREEN
                    || (currentRoad.getLengthMeters() - currentRoad.getStopLineBufferMeters() - positionAlongRoad) > 26.0)
                && (type == VehicleType.AMBULANCE || canFilterThroughGaps()
                    || (currentRoad.getLengthMeters() - currentRoad.getStopLineBufferMeters() - positionAlongRoad) > 26.0)
                && (type == VehicleType.AMBULANCE || speed > 0.3 || leaderGap > 2.2)) {
            double chaosFactor = chaos.getChaosLevel() / 100.0;
            double maxLatSpeed = type == VehicleType.AMBULANCE
                    ? 0.90 // urgent but safe lateral move into a real gap only
                    : canFilterThroughGaps()
                    ? (type == VehicleType.RICKSHAW ? 0.70 : 1.35) // ASSUMPTION: m/s lateral filtering speed
                    : 0.55;
            boolean shouldTry = type == VehicleType.AMBULANCE
                    || (chaosFactor > 0.0 && (canFilterThroughGaps()
                        ? random.nextDouble() < (0.92 * chaosFactor) * (chaos.allowsGapSqueezing() ? 1.0 : driverStyle.getOvertakeProbability())
                        : (currentRoad.getLanes() > 1 && random.nextDouble() < (0.35 * chaosFactor) * driverStyle.getOvertakeProbability())));
            if (shouldTry) {
                if (type == VehicleType.AMBULANCE) {
                    // Highest priority, still no ghosting: seek a side lane
                    // EARLY, while the leader is still ahead -- either a
                    // lane clear to the stop line, or a lane whose gap
                    // beside/ahead is meaningfully better than queueing
                    // behind this leader (the old rule required the whole
                    // lane clear to the stop line, so in a real queue no
                    // lane ever qualified and the ambulance never moved
                    // sideways). attemptLateralShift refuses body overlap;
                    // with no better gap it queues in the jam as before.
                    double clearLat = bestAmbulanceLane(
                            sameRoadVehicles, currentRoad, leaderGap, leaderSpeed, minLat, maxLat);
                    if (!Double.isNaN(clearLat)) {
                        ambulanceTargetLat = clearLat;
                    }
                    if (!Double.isNaN(ambulanceTargetLat)
                            && Math.abs(ambulanceTargetLat - lateralOffsetMeters) > 0.05) {
                        double step = Math.signum(ambulanceTargetLat - lateralOffsetMeters)
                                * Math.min(Math.abs(ambulanceTargetLat - lateralOffsetMeters),
                                        maxLatSpeed * dt);
                        attemptLateralShift(sameRoadVehicles, step, minLat, maxLat);
                    } else if (!Double.isNaN(ambulanceTargetLat)) {
                        ambulanceTargetLat = Double.NaN; // arrived in the side lane
                    }
                    leader = findOverlappingLeader(sameRoadVehicles, lateralOffsetMeters);
                    leaderGap = leader != null
                            ? (leader.getPositionAlongRoad() - leader.getLength()) - positionAlongRoad
                            : Double.POSITIVE_INFINITY;
                    leaderSpeed = leader != null ? leader.getSpeed() : idm.desiredSpeedMps();
                } else {
                if (preferredSqueezeDir == 0) {
                    preferredSqueezeDir = random.nextBoolean() ? -1 : 1;
                }
                double step = maxLatSpeed * dt;
                boolean shifted = attemptLateralShift(sameRoadVehicles, preferredSqueezeDir * step, minLat, maxLat);
                if (!shifted) {
                    preferredSqueezeDir = -preferredSqueezeDir;
                    shifted = attemptLateralShift(sameRoadVehicles, preferredSqueezeDir * step, minLat, maxLat);
                }
                if (shifted && leaderGap < 10.0 && metrics != null && squeezeCooldown <= 0.0) {
                    metrics.recordLateralSqueeze();
                    squeezeCooldown = 1.5;
                }
                leader = findOverlappingLeader(sameRoadVehicles, lateralOffsetMeters);
                leaderGap = leader != null
                        ? (leader.getPositionAlongRoad() - leader.getLength()) - positionAlongRoad
                        : Double.POSITIVE_INFINITY;
                leaderSpeed = leader != null ? leader.getSpeed() : idm.desiredSpeedMps();
                }
            }
        } else if (type == VehicleType.AMBULANCE && !Double.isNaN(ambulanceTargetLat)
                && Math.abs(ambulanceTargetLat - lateralOffsetMeters) > 0.05) {
            // Finish an ambulance lane change already started, even if the
            // leader briefly cleared: re-centering mid-change pulled it
            // back behind the bus it was passing.
            double step = Math.signum(ambulanceTargetLat - lateralOffsetMeters)
                    * Math.min(Math.abs(ambulanceTargetLat - lateralOffsetMeters), 0.90 * dt);
            attemptLateralShift(sameRoadVehicles, step, minLat, maxLat);
        } else if (!canFilterThroughGaps() && !guardHold) {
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
        double stopLinePos = Math.max(0.0, currentRoad.getLengthMeters() - currentRoad.getStopLineBufferMeters());
        double distToStop = stopLinePos - positionAlongRoad;
        boolean mustStopForSignal = false;

        if (!currentRoad.getId().equals(decidedSignalRoadId)) {
            decidedSignalRoadId = currentRoad.getId();
            // Long vehicles never run a red: a bus/ambulance entering
            // against a conflicting green is what stopped diagonal in
            // the box. Others keep only a rare chaos violation.
            double compliance = (type == VehicleType.BUS || type == VehicleType.AMBULANCE)
                    ? 1.0
                    : Math.max(0.97, driverStyle.getRedLightComplianceProbability() - chaos.getRedLightRunChance() * 0.1);
            decidedRunRedLight = random.nextDouble() > compliance;
        }

        if (distToStop >= -1.0 && distToStop <= 55.0) {
            if (signalPhase == SignalPhase.RED) {
                // Chaos red-running never into a person on/near the zebra.
                mustStopForSignal = !decidedRunRedLight || !downstreamClear
                        || (pedestrianDistAhead >= 0.0 && pedestrianDistAhead <= distToStop + 9.0);
            } else if (signalPhase == SignalPhase.YELLOW) {
                double stoppingDist = (speed * speed) / (2.0 * Math.max(1.0, idm.comfortDecelMps2()));
                boolean inDilemmaClear = distToStop < 16.0 && stoppingDist > distToStop && speed > 4.0;
                mustStopForSignal = !inDilemmaClear && !decidedRunRedLight;
            } else if (!downstreamClear && distToStop <= 55.0) {
                // Never enter a junction whose exit is blocked: that is
                // what left vehicles stuck sideways in the box. Chaos
                // drivers still run reds elsewhere, but not into a
                // blocked exit.
                mustStopForSignal = true;
            }
        }

        // Near-miss conflict check (TTC < 1.5s)
        if (leader != null && leaderGap > 0.0 && (speed - leaderSpeed) > 0.5) {
            double ttc = leaderGap / (speed - leaderSpeed);
            if (ttc < 1.5 && metrics != null && nearMissCooldown <= 0.0) {
                metrics.recordNearMiss();
                nearMissCooldown = 2.0;
            }
        }

        // 4. Effective gap combines physical leader, signal stop line, and crossing pedestrians
        double effectiveGap = leaderGap;
        double effectiveDeltaV = speed - leaderSpeed;
        if (mustStopForSignal && distToStop >= 0.0 && distToStop + idm.minGapMeters() * 0.55 < effectiveGap) {
            // IDM equilibrium gap is minGap, so offsetting by 0.55*minGap
            // puts the front bumper just before the painted stop line
            // (before the zebra), not a full car gap back on the road.
            effectiveGap = Math.max(0.05, distToStop + idm.minGapMeters() * 0.55);
            effectiveDeltaV = speed;
        }
        if (guardHold) {
            // Junction collision guard hold: brake to a stop before the
            // conflict space even if already past the stop line (the old
            // code only set the signal red, which vehicles inside the box
            // correctly ignore, so the guard never actually braked them).
            double holdGap = Math.max(0.8, speed * 0.7);
            if (holdGap < effectiveGap) {
                effectiveGap = holdGap;
                effectiveDeltaV = speed;
            }
        }
        boolean pedestrianHold = pedestrianDistAhead >= 0.0
                && pedestrianDistAhead <= Math.max(2.5, speed * 1.1);
        if (pedestrianDistAhead >= 0.0 && pedestrianDistAhead - 0.6 < effectiveGap) {
            // Stop before the person. If the person is on the zebra beyond
            // the stop line, stop AT the stop line instead of creeping
            // onto the zebra to just behind them.
            double pedGap = pedestrianDistAhead - 0.6;
            if (distToStop >= 0.0 && pedestrianDistAhead > distToStop) {
                pedGap = Math.min(pedGap, distToStop + idm.minGapMeters() * 0.55);
            }
            effectiveGap = Math.max(0.05, pedGap);
            effectiveDeltaV = speed;
        }

        // 5. Compute IDM acceleration and integrate kinematics (with turning speed cap)
        double targetDesiredSpeed = Math.min(idm.desiredSpeedMps(), emergencySpeedCapMps);
        if (type == VehicleType.AMBULANCE && !Double.isNaN(ambulanceTargetLat)
                && Math.abs(ambulanceTargetLat - lateralOffsetMeters) > 0.05) {
            // Pass slowly while between lanes, beside the queue.
            targetDesiredSpeed = Math.min(targetDesiredSpeed, 6.0);
        }
        if (type == VehicleType.AMBULANCE) {
            // Also pass slowly alongside a slow/stopped vehicle in the
            // next lane, not only while changing lanes.
            for (Vehicle other : sameRoadVehicles) {
                if (other != this
                        && Math.abs(other.lateralOffsetMeters - lateralOffsetMeters) < 4.5
                        && other.positionAlongRoad > positionAlongRoad - length
                        && other.positionAlongRoad - other.length < positionAlongRoad + 6.0
                        && other.speed < targetDesiredSpeed * 0.6) {
                    targetDesiredSpeed = Math.min(targetDesiredSpeed,
                            Math.max(6.0, other.speed + 5.0));
                    break;
                }
            }
        }
        if (turningApproach && distToStop >= 0.0 && distToStop <= 18.0) {
            targetDesiredSpeed = Math.min(targetDesiredSpeed, 7.0); // ASSUMPTION: 25 km/h turning speed
        }
        acceleration = IdmModel.computeAcceleration(speed, effectiveDeltaV, effectiveGap, idm);
        if (acceleration < -3.0 && metrics != null && hardBrakeCooldown <= 0.0) {
            metrics.recordHardBraking();
            hardBrakeCooldown = 2.0;
        }
        double nextSpeed = Math.max(0.0, Math.min(targetDesiredSpeed, speed + acceleration * dt));
        double prevPos = positionAlongRoad;
        double nextPos = positionAlongRoad + 0.5 * (speed + nextSpeed) * dt;

        // 6. Strict no-overlap bounding-box invariant guard against all same-road vehicles
        double myEffLat = getEffectiveLateralOffset();
        for (Vehicle other : sameRoadVehicles) {
            if (other == this) {
                continue;
            }
            if (Math.abs(other.getEffectiveLateralOffset() - myEffLat) < (width + other.width) * 0.5 + 0.15) {
                if (other.positionAlongRoad > positionAlongRoad
                        || (other.positionAlongRoad == positionAlongRoad && other.id.compareTo(id) > 0)) {
                    double maxAllowedPos = (other.positionAlongRoad - other.length) - 0.25;
                    if (nextPos > maxAllowedPos) {
                        nextPos = Math.max(positionAlongRoad, maxAllowedPos);
                        nextSpeed = Math.min(nextSpeed, Math.max(0.0, other.speed));
                        if (nextPos <= positionAlongRoad + 0.01) {
                            nextSpeed = 0.0;
                            acceleration = Math.min(acceleration, -1.0);
                        }
                    }
                }
            }
        }

        if (pedestrianHold) {
            nextSpeed = Math.min(nextSpeed, Math.max(0.0, speed - 4.0 * dt));
            if (speed < 0.6 && pedestrianDistAhead < 2.5) {
                nextSpeed = 0.0;
                nextPos = positionAlongRoad;
            } else {
                nextPos = Math.min(nextPos,
                        positionAlongRoad + 0.5 * (speed + nextSpeed) * dt);
            }
        }
        if (guardHold) {
            // Hard hold: firm braking and no creep into the conflict
            // space. IDM alone let held vehicles inch forward until
            // their bodies overlapped the vehicle they were yielding to.
            nextSpeed = Math.min(nextSpeed, Math.max(0.0, speed - 3.5 * dt));
            if (speed < 0.6) {
                nextSpeed = 0.0;
                nextPos = positionAlongRoad;
            } else {
                nextPos = Math.min(nextPos,
                        positionAlongRoad + 0.5 * (speed + nextSpeed) * dt);
            }
        }
        if (mustStopForSignal && distToStop >= 0.0 && nextPos > stopLinePos + 0.2) {
            // Hard stop-line clamp: IDM overshoot at approach speed was
            // leaving front bumpers stopped on the zebra.
            nextPos = Math.max(positionAlongRoad, stopLinePos + 0.2);
            if (nextPos <= positionAlongRoad + 0.01) {
                nextSpeed = 0.0;
            } else {
                nextSpeed = Math.min(nextSpeed, Math.max(0.0, (nextPos - positionAlongRoad) / Math.max(dt, 1e-6)));
            }
        }
        speed = nextSpeed;
        positionAlongRoad = nextPos;
        if (decidedRunRedLight && signalPhase == SignalPhase.RED
                && prevPos < stopLinePos && positionAlongRoad >= stopLinePos
                && !currentRoad.getId().equals(redViolationRecordedRoadId)) {
            redViolationRecordedRoadId = currentRoad.getId();
            if (metrics != null) {
                metrics.recordRedLightViolation();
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

    /** Slow careful cap while an ambulance passes a red signal through a clear gap. */
    public void setEmergencySpeedCapMps(double capMps) {
        this.emergencySpeedCapMps = capMps > 0.0 ? capMps : Double.POSITIVE_INFINITY;
    }

    /**
     * True when some lane (current or side lane) is physically clear from
     * this vehicle to the stop line: no body overlapping that lane's
     * envelope beside/ahead up to the line. In a full jam every lane is
     * blocked and this is false, so the ambulance queues instead of
     * ghosting through.
     */
    public boolean hasClearLaneToStopLine(List<Vehicle> sameRoadVehicles, Road currentRoad) {
        return !Double.isNaN(clearLaneLateralToStopLine(sameRoadVehicles, currentRoad));
    }

    private double clearLaneLateralToStopLine(List<Vehicle> sameRoadVehicles, Road currentRoad) {
        ensureLateralInitialized(currentRoad);
        double stopLinePos = Math.max(0.0,
                currentRoad.getLengthMeters() - currentRoad.getStopLineBufferMeters());
        if (positionAlongRoad >= stopLinePos) {
            return lateralOffsetMeters; // already clearing the box; guard/downstream decide
        }
        double best = Double.NaN;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int l = 0; l < currentRoad.getLanes(); l++) {
            double candidateLat = (l - (currentRoad.getLanes() - 1) / 2.0) * LANE_WIDTH_METERS;
            boolean blocked = false;
            for (Vehicle other : sameRoadVehicles) {
                if (other == this) {
                    continue;
                }
                if (Math.abs(other.lateralOffsetMeters - candidateLat)
                        < (width + other.width) * 0.5 + LATERAL_CLEARANCE_METERS
                        && other.positionAlongRoad > positionAlongRoad - length
                        && other.positionAlongRoad - other.length < stopLinePos + 1.0) {
                    blocked = true;
                    break;
                }
            }
            if (!blocked && Math.abs(candidateLat - lateralOffsetMeters) < bestDist) {
                bestDist = Math.abs(candidateLat - lateralOffsetMeters);
                best = candidateLat;
            }
        }
        return best;
    }

    /**
     * Best side lane for an ambulance blocked by a slow/stopped leader:
     * a lane clear to the stop line if one exists, otherwise a lane with
     * no body beside the ambulance, a safe gap behind, and a gap ahead
     * meaningfully larger than queueing behind the current leader (or a
     * clearly faster leader). Returns NaN in a full jam -- no space, the
     * ambulance queues and never ghosts through a body.
     */
    private double bestAmbulanceLane(List<Vehicle> sameRoadVehicles, Road currentRoad,
            double leaderGap, double leaderSpeed, double minLat, double maxLat) {
        double clear = clearLaneLateralToStopLine(sameRoadVehicles, currentRoad);
        if (!Double.isNaN(clear)) {
            return Math.abs(clear - lateralOffsetMeters) > 0.05 ? clear : Double.NaN;
        }
        // Start a better-gap lane change early, not beside the junction
        // box where turning glide paths converge and bodies overlap
        // diagonally. Near the stop line only a genuinely clear lane
        // (above) is used.
        double distToStop = (currentRoad.getLengthMeters()
                - currentRoad.getStopLineBufferMeters()) - positionAlongRoad;
        if (distToStop <= 20.0) {
            return Double.NaN;
        }
        double best = Double.NaN;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int l = 0; l < currentRoad.getLanes(); l++) {
            double candidateLat = (l - (currentRoad.getLanes() - 1) / 2.0) * LANE_WIDTH_METERS;
            if (Math.abs(candidateLat - lateralOffsetMeters) < 0.4
                    || candidateLat < minLat - 0.01 || candidateLat > maxLat + 0.01) {
                continue;
            }
            double aheadGap = Double.POSITIVE_INFINITY;
            double aheadSpeed = Double.POSITIVE_INFINITY;
            double behindGap = Double.POSITIVE_INFINITY;
            boolean bodyBeside = false;
            for (Vehicle other : sameRoadVehicles) {
                if (other == this
                        || Math.abs(other.lateralOffsetMeters - candidateLat)
                                >= (width + other.width) * 0.5 + LATERAL_CLEARANCE_METERS) {
                    continue;
                }
                double rear = other.positionAlongRoad - other.length;
                if (other.positionAlongRoad > positionAlongRoad - length - 1.0
                        && rear < positionAlongRoad + 1.0) {
                    bodyBeside = true;
                    break;
                }
                if (rear >= positionAlongRoad && rear - positionAlongRoad < aheadGap) {
                    aheadGap = rear - positionAlongRoad;
                    aheadSpeed = other.speed;
                }
                if (other.positionAlongRoad <= positionAlongRoad - length) {
                    behindGap = Math.min(behindGap,
                            (positionAlongRoad - length) - other.positionAlongRoad);
                }
            }
            if (bodyBeside || behindGap < 1.5) {
                continue; // no room beside, or would cut in on the vehicle behind
            }
            boolean betterGap = aheadGap >= Math.max(9.0, leaderGap + 6.0);
            boolean fasterLane = aheadGap >= 7.0 && aheadGap > leaderGap + 4.0
                    && aheadSpeed > leaderSpeed + 2.5;
            if (!betterGap && !fasterLane) {
                continue;
            }
            double score = Math.min(aheadGap, 80.0)
                    - Math.abs(candidateLat - lateralOffsetMeters) * 2.0;
            if (score > bestScore) {
                bestScore = score;
                best = candidateLat;
            }
        }
        return best;
    }

    private Vehicle findOverlappingLeader(List<Vehicle> sameRoadVehicles, double lat) {
        Vehicle best = null;
        double bestPos = Double.POSITIVE_INFINITY;
        for (Vehicle other : sameRoadVehicles) {
            if (other == this || other.positionAlongRoad <= positionAlongRoad) {
                continue;
            }
            double latDist = Math.abs(other.lateralOffsetMeters - lat);
            if (latDist < (width + other.width) * 0.5 + LATERAL_CLEARANCE_METERS) {
                if (other.positionAlongRoad < bestPos) {
                    bestPos = other.positionAlongRoad;
                    best = other;
                }
            }
        }
        return best;
    }

    private boolean attemptLateralShift(
            List<Vehicle> sameRoadVehicles, double deltaLat, double minLat, double maxLat) {
        double candidateLat = Math.max(minLat, Math.min(maxLat, lateralOffsetMeters + deltaLat));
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

    /** Sets the nominal lane (used when placing a vehicle into a specific lane, e.g. broken-down bus). */
    public void setLane(int lane) {
        this.lane = Math.max(0, lane);
    }

    public void setPositionAlongRoad(double positionAlongRoad) {
        this.positionAlongRoad = Math.max(0.0, positionAlongRoad);
    }

    /** Held at a blocked road end: clamp to the road length and stop, so
     *  retained speed cannot creep the vehicle past the end next tick. */
    public void holdAtRoadEnd(double roadLengthMeters) {
        this.positionAlongRoad = Math.min(this.positionAlongRoad, Math.max(0.0, roadLengthMeters));
        this.speed = 0.0;
        this.acceleration = 0.0;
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

    /**
     * Conditional ambulance yield (Riazul's rule): if there is space beside
     * this vehicle, move aside out of the ambulance path and ease off; if
     * there is no space (jam), do not freeze in place -- keep creeping with
     * the queue and the ambulance waits behind like real Dhaka traffic.
     * attemptLateralShift refuses any move into another body.
     */
    public void yieldForAmbulance(Road currentRoad, List<Vehicle> sameRoadVehicles,
            boolean canChangeLeft, boolean canChangeRight) {
        yieldForAmbulance(currentRoad, sameRoadVehicles, lateralOffsetMeters);
    }

    public void yieldForAmbulance(Road currentRoad, List<Vehicle> sameRoadVehicles, double ambulanceLat) {
        // WAITING (queued at a signal) vehicles can still shuffle aside;
        // only PARKED / BROKEN_DOWN bodies cannot move for an ambulance.
        if (type == VehicleType.AMBULANCE || state == ParkedState.INSTANCE
                || state == BrokenDownState.INSTANCE) {
            return;
        }
        double halfRoadW = (currentRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        double minLat = -halfRoadW + width / 2.0 + 0.1;
        double maxLat = halfRoadW - width / 2.0 - 0.1;
        double away = Math.abs(lateralOffsetMeters - ambulanceLat) > 0.3
                ? Math.signum(lateralOffsetMeters - ambulanceLat)
                : (lateralOffsetMeters <= 0.0 ? -1.0 : 1.0); // toward nearer kerb
        boolean moved = attemptLateralShift(sameRoadVehicles, away * 0.04, minLat, maxLat);
        if (!moved) {
            moved = attemptLateralShift(sameRoadVehicles, -away * 0.04, minLat, maxLat);
        }
        if (moved && Math.abs(lateralOffsetMeters - ambulanceLat) < (width + 1.95) * 0.5 + 0.35) {
            speed = Math.min(speed, 2.5); // ease off while clearing the path
        }
        // No space: speed untouched, queue keeps creeping, ambulance queues.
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
        ambulanceTargetLat = Double.NaN;
        double nextHalfW = (nextRoad.getLanes() * LANE_WIDTH_METERS) / 2.0;
        double maxLat = Math.max(0.0, nextHalfW - width / 2.0 - 0.1);
        lateralOffsetMeters = Math.max(-maxLat, Math.min(maxLat, lateralOffsetMeters));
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

        double targetDist = Math.max(0.0, Math.min(road.getLengthMeters(), positionAlongRoad));
        double walked = 0.0;
        double segX1 = pts.get(0).x();
        double segY1 = pts.get(0).y();
        double segX2 = pts.get(pts.size() - 1).x();
        double segY2 = pts.get(pts.size() - 1).y();
        double ratio = 1.0;

        for (int i = 0; i < pts.size() - 1; i++) {
            double ax = pts.get(i).x();
            double ay = pts.get(i).y();
            double bx = pts.get(i + 1).x();
            double by = pts.get(i + 1).y();
            double segLen = Math.hypot(bx - ax, by - ay);
            if (walked + segLen >= targetDist || i == pts.size() - 2) {
                segX1 = ax;
                segY1 = ay;
                segX2 = bx;
                segY2 = by;
                ratio = segLen > 1e-6 ? Math.max(0.0, Math.min(1.0, (targetDist - walked) / segLen)) : 0.0;
                break;
            }
            walked += segLen;
        }

        double dx = segX2 - segX1;
        double dy = segY2 - segY1;
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) {
            this.x = segX1;
            this.y = segY1;
            return;
        }

        this.heading = Math.atan2(dy, dx);
        ensureLateralInitialized(road);
        double laneOffset = lateralOffsetMeters + lateralDriftMeters;
        double nx = dy / len;
        double ny = -dx / len;

        this.x = segX1 + dx * ratio + nx * laneOffset;
        this.y = segY1 + dy * ratio + ny * laneOffset;
    }

    protected void startTimedStop(VehicleState stopState, double durationSeconds) {
        if (durationSeconds <= 0.0) {
            return; // skipped stop: do not freeze speed/state for a zero dwell
        }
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

    public int getRouteIndex() {
        return routeIndex;
    }

    public double getEffectiveLateralOffset() {
        return lateralOffsetMeters + lateralDriftMeters;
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
