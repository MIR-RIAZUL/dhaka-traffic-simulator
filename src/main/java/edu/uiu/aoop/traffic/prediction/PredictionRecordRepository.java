package edu.uiu.aoop.traffic.prediction;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PredictionRecordRepository extends JpaRepository<PredictionRecord, Long> {

    List<PredictionRecord> findTop50ByOrderByCreatedAtDesc();

    /** Past predictions with a recorded actual, for the historical baseline. */
    List<PredictionRecord> findByDayTypeAndHourOfDayAndActualSpeedKmhIsNotNull(String dayType, int hourOfDay);
}
