package edu.uiu.aoop.traffic.reference;

import edu.uiu.aoop.traffic.strategy.DayType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** User-entered real-world corridor speed observation stored in H2 for reference calibration. */
@Entity
@Table(name = "real_world_observations")
public class RealWorldObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private DayType dayType = DayType.WEEKDAY;

    private int hourOfDay;
    private double observedSpeedKmh;
    private String note;
    private String source;
    private Instant createdAt = Instant.now();

    public RealWorldObservation() {
    }

    public RealWorldObservation(
            DayType dayType,
            int hourOfDay,
            double observedSpeedKmh,
            String note,
            String source) {
        this.dayType = dayType == null ? DayType.WEEKDAY : dayType;
        this.hourOfDay = Math.max(0, Math.min(23, hourOfDay));
        this.observedSpeedKmh = observedSpeedKmh;
        this.note = note;
        this.source = source;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public DayType getDayType() {
        return dayType;
    }

    public int getHourOfDay() {
        return hourOfDay;
    }

    public double getObservedSpeedKmh() {
        return observedSpeedKmh;
    }

    public String getNote() {
        return note;
    }

    public String getSource() {
        return source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
