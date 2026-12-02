package edu.uiu.aoop.traffic.scenario;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Aggregated multiplicative modifiers and road-level disruptions applied by active scenarios. */
public final class ScenarioModifiers {

    private double speedMultiplier = 1.0;
    private double brakingFactor = 1.0;
    private double headwayMultiplier = 1.0;
    private double pedestrianSpeedMultiplier = 1.0;
    private double spawnRateMultiplier = 1.0;
    private double motorbikeWeightFactor = 1.0;
    private double carWeightFactor = 1.0;
    private double busWeightFactor = 1.0;
    private double rickshawWeightFactor = 1.0;
    private boolean busStopsEnabled = false;
    private boolean encroachmentEnabled = false;
    private final Set<String> closedRoadIds = new HashSet<>();
    private final Map<String, Double> roadSpeedOverrides = new HashMap<>();

    public void multiplySpeed(double factor) {
        this.speedMultiplier *= factor;
    }

    public void multiplyBraking(double factor) {
        this.brakingFactor *= factor;
    }

    public void multiplyHeadway(double factor) {
        this.headwayMultiplier *= factor;
    }

    public void multiplyPedestrianSpeed(double factor) {
        this.pedestrianSpeedMultiplier *= factor;
    }

    public void setBusStopsEnabled(boolean enabled) {
        this.busStopsEnabled = enabled;
    }

    public void setEncroachmentEnabled(boolean enabled) {
        this.encroachmentEnabled = enabled;
    }

    public void multiplySpawnRate(double factor) {
        this.spawnRateMultiplier *= factor;
    }

    public void multiplyMotorbikeWeight(double factor) {
        this.motorbikeWeightFactor *= factor;
    }

    public void multiplyCarWeight(double factor) {
        this.carWeightFactor *= factor;
    }

    public void multiplyBusWeight(double factor) {
        this.busWeightFactor *= factor;
    }

    public void multiplyRickshawWeight(double factor) {
        this.rickshawWeightFactor *= factor;
    }

    public void closeRoad(String roadId) {
        this.closedRoadIds.add(roadId);
    }

    public void slowRoad(String roadId, double factor) {
        this.roadSpeedOverrides.merge(roadId, factor, (a, b) -> a * b);
    }

    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public double getBrakingFactor() {
        return brakingFactor;
    }

    public double getHeadwayMultiplier() {
        return headwayMultiplier;
    }

    public double getPedestrianSpeedMultiplier() {
        return pedestrianSpeedMultiplier;
    }

    public boolean isBusStopsEnabled() {
        return busStopsEnabled;
    }

    public boolean isEncroachmentEnabled() {
        return encroachmentEnabled;
    }

    public double getSpawnRateMultiplier() {
        return spawnRateMultiplier;
    }

    public double getMotorbikeWeightFactor() {
        return motorbikeWeightFactor;
    }

    public double getCarWeightFactor() {
        return carWeightFactor;
    }

    public double getBusWeightFactor() {
        return busWeightFactor;
    }

    public double getRickshawWeightFactor() {
        return rickshawWeightFactor;
    }

    public Set<String> getClosedRoadIds() {
        return Set.copyOf(closedRoadIds);
    }

    public Map<String, Double> getRoadSpeedOverrides() {
        return Map.copyOf(roadSpeedOverrides);
    }
}
