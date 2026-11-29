package edu.uiu.aoop.traffic.reference;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RealWorldObservationRepository extends JpaRepository<RealWorldObservation, Long> {
    List<RealWorldObservation> findAllByOrderByDayTypeAscHourOfDayAsc();
}
