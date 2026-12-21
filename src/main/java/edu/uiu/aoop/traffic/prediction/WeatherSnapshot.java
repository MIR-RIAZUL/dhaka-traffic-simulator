package edu.uiu.aoop.traffic.prediction;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Weather snapshot stored periodically by the data collector. */
@Entity
@Table(name = "weather_snapshots")
public class WeatherSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant capturedAt = Instant.now();
    private Double temperatureC;
    private Double precipitationMm;
    private Integer precipitationProbabilityPercent;
    private String description;
    private String source;

    public WeatherSnapshot() {
    }

    public WeatherSnapshot(WeatherClient.WeatherInfo weather) {
        this.capturedAt = Instant.now();
        this.temperatureC = weather.temperatureC();
        this.precipitationMm = weather.precipitationMm();
        this.precipitationProbabilityPercent = weather.precipitationProbabilityPercent();
        this.description = weather.description();
        this.source = weather.source();
    }

    public Long getId() {
        return id;
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public Double getTemperatureC() {
        return temperatureC;
    }

    public Double getPrecipitationMm() {
        return precipitationMm;
    }

    public Integer getPrecipitationProbabilityPercent() {
        return precipitationProbabilityPercent;
    }

    public String getDescription() {
        return description;
    }

    public String getSource() {
        return source;
    }
}
