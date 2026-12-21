package edu.uiu.aoop.traffic.reference;

import edu.uiu.aoop.traffic.reference.RealWorldReferenceService.AutoMatchResult;
import edu.uiu.aoop.traffic.reference.RealWorldReferenceService.ComparisonRow;
import edu.uiu.aoop.traffic.jobs.SimulationJobService;
import edu.uiu.aoop.traffic.strategy.DayType;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST API for manual real-world reference observations (H2) and auto-match calibration. */
@RestController
@RequestMapping("/api/reference")
public class RealWorldReferenceController {

    private final RealWorldReferenceService service;
    private final SimulationJobService jobs;

    public RealWorldReferenceController(RealWorldReferenceService service, SimulationJobService jobs) {
        this.service = service;
        this.jobs = jobs;
    }

    @GetMapping
    public List<ComparisonRow> list() {
        // May run headless hour simulations (cached); keep off the HTTP thread.
        return jobs.submitAndWait("reference comparison", ctx -> service.listWithComparison(), 600);
    }

    @PostMapping
    public ComparisonRow add(@RequestBody AddObservationRequest request) {
        if (request == null || request.dayType() == null) {
            throw new IllegalArgumentException("dayType is required (WEEKDAY, FRIDAY or WEEKEND)");
        }
        if (request.hourOfDay() < 0 || request.hourOfDay() > 23) {
            throw new IllegalArgumentException("hourOfDay must be 0-23, got " + request.hourOfDay());
        }
        return jobs.submitAndWait("add reference observation", ctx -> service.addObservation(
                request.dayType(),
                request.hourOfDay(),
                request.observedSpeedKmh(),
                request.note(),
                request.source()), 600);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        service.deleteObservation(id);
    }

    @PostMapping("/auto-match")
    public AutoMatchResult autoMatch() {
        // Calibration sweep (36 headless runs) on the worker pool.
        return jobs.submitAndWait("calibration auto-match", ctx -> service.autoMatch(), 900);
    }

    public record AddObservationRequest(
            DayType dayType,
            int hourOfDay,
            double observedSpeedKmh,
            String note,
            String source) {
    }
}
