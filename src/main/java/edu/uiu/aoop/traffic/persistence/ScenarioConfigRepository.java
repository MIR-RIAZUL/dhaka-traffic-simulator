package edu.uiu.aoop.traffic.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for saved simulation configurations. */
public interface ScenarioConfigRepository extends JpaRepository<ScenarioConfig, Long> {
}
