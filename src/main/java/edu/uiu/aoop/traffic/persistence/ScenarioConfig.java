package edu.uiu.aoop.traffic.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** JPA entity persisting repeatable simulation configurations in H2. */
@Entity
@Table(name = "scenario_configs")
public class ScenarioConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String signalStrategy;

    @Column(nullable = false)
    private String scenarios;

    private double spawnRate;

    @Column(length = 512)
    private String trafficMix;

    @Column(length = 512)
    private String driverStyleMix;

    private long randomSeed;

    // Added for complete save/load. Nullable so rows saved by older versions
    // load with sensible defaults instead of zeros.
    private Integer chaosLevel;
    private String trafficProfile;
    private String dayType;
    private Double clockMinutesOfDay;
    private Integer speedMultiplier;

    /** Serialised RECOMMENDED plan: I1=main,cross,offset;I2=... (null unless strategy is RECOMMENDED). */
    @Column(length = 1024)
    private String recommendedPlan;

    public ScenarioConfig() {
    }

    public ScenarioConfig(
            String name,
            String signalStrategy,
            String scenarios,
            double spawnRate,
            String trafficMix,
            String driverStyleMix,
            long randomSeed) {
        this.name = name;
        this.signalStrategy = signalStrategy;
        this.scenarios = scenarios;
        this.spawnRate = spawnRate;
        this.trafficMix = trafficMix;
        this.driverStyleMix = driverStyleMix;
        this.randomSeed = randomSeed;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSignalStrategy() {
        return signalStrategy;
    }

    public void setSignalStrategy(String signalStrategy) {
        this.signalStrategy = signalStrategy;
    }

    public String getScenarios() {
        return scenarios;
    }

    public void setScenarios(String scenarios) {
        this.scenarios = scenarios;
    }

    public double getSpawnRate() {
        return spawnRate;
    }

    public void setSpawnRate(double spawnRate) {
        this.spawnRate = spawnRate;
    }

    public String getTrafficMix() {
        return trafficMix;
    }

    public void setTrafficMix(String trafficMix) {
        this.trafficMix = trafficMix;
    }

    public String getDriverStyleMix() {
        return driverStyleMix;
    }

    public void setDriverStyleMix(String driverStyleMix) {
        this.driverStyleMix = driverStyleMix;
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(long randomSeed) {
        this.randomSeed = randomSeed;
    }

    public Integer getChaosLevel() {
        return chaosLevel;
    }

    public void setChaosLevel(Integer chaosLevel) {
        this.chaosLevel = chaosLevel;
    }

    public String getTrafficProfile() {
        return trafficProfile;
    }

    public void setTrafficProfile(String trafficProfile) {
        this.trafficProfile = trafficProfile;
    }

    public String getDayType() {
        return dayType;
    }

    public void setDayType(String dayType) {
        this.dayType = dayType;
    }

    public Double getClockMinutesOfDay() {
        return clockMinutesOfDay;
    }

    public void setClockMinutesOfDay(Double clockMinutesOfDay) {
        this.clockMinutesOfDay = clockMinutesOfDay;
    }

    public Integer getSpeedMultiplier() {
        return speedMultiplier;
    }

    public void setSpeedMultiplier(Integer speedMultiplier) {
        this.speedMultiplier = speedMultiplier;
    }

    public String getRecommendedPlan() {
        return recommendedPlan;
    }

    public void setRecommendedPlan(String recommendedPlan) {
        this.recommendedPlan = recommendedPlan;
    }
}
