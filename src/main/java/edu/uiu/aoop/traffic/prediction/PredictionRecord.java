package edu.uiu.aoop.traffic.prediction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A stored prediction plus (later) the observed actual speed, so prediction
 * accuracy can be measured honestly over time and past actuals can feed the
 * historical baseline. Persisted in file-based H2.
 */
@Entity
@Table(name = "prediction_records")
public class PredictionRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate targetDate;
    private LocalTime targetTime;
    private String dayType;
    private int hourOfDay;

    @Column(length = 256)
    private String exceptions;

    private double predictedAvgSpeedKmh;
    private double predictedTravelTimeMinutes;
    private String congestionLevel;
    private int confidencePercent;
    private boolean insufficientData;

    private Double actualSpeedKmh;
    private Instant actualRecordedAt;
    private Instant createdAt = Instant.now();

    public PredictionRecord() {
    }

    public PredictionRecord(
            LocalDate targetDate,
            LocalTime targetTime,
            String dayType,
            String exceptions,
            double predictedAvgSpeedKmh,
            double predictedTravelTimeMinutes,
            String congestionLevel,
            int confidencePercent,
            boolean insufficientData) {
        this.targetDate = targetDate;
        this.targetTime = targetTime;
        this.dayType = dayType;
        this.hourOfDay = targetTime != null ? targetTime.getHour() : 0;
        this.exceptions = exceptions;
        this.predictedAvgSpeedKmh = predictedAvgSpeedKmh;
        this.predictedTravelTimeMinutes = predictedTravelTimeMinutes;
        this.congestionLevel = congestionLevel;
        this.confidencePercent = confidencePercent;
        this.insufficientData = insufficientData;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public LocalTime getTargetTime() {
        return targetTime;
    }

    public String getDayType() {
        return dayType;
    }

    public int getHourOfDay() {
        return hourOfDay;
    }

    public String getExceptions() {
        return exceptions;
    }

    public double getPredictedAvgSpeedKmh() {
        return predictedAvgSpeedKmh;
    }

    public double getPredictedTravelTimeMinutes() {
        return predictedTravelTimeMinutes;
    }

    public String getCongestionLevel() {
        return congestionLevel;
    }

    public int getConfidencePercent() {
        return confidencePercent;
    }

    public boolean isInsufficientData() {
        return insufficientData;
    }

    public Double getActualSpeedKmh() {
        return actualSpeedKmh;
    }

    public void setActualSpeedKmh(Double actualSpeedKmh) {
        this.actualSpeedKmh = actualSpeedKmh;
    }

    public Instant getActualRecordedAt() {
        return actualRecordedAt;
    }

    public void setActualRecordedAt(Instant actualRecordedAt) {
        this.actualRecordedAt = actualRecordedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
