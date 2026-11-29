package edu.uiu.aoop.traffic.reference;

import edu.uiu.aoop.traffic.reference.RealWorldReferenceService.AutoMatchResult;
import edu.uiu.aoop.traffic.reference.RealWorldReferenceService.ComparisonRow;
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

    public RealWorldReferenceController(RealWorldReferenceService service) {
        this.service = service;
    }

    @GetMapping
    public List<ComparisonRow> list() {
        return service.listWithComparison();
    }

    @PostMapping
    public ComparisonRow add(@RequestBody AddObservationRequest request) {
        return service.addObservation(
                request.dayType(),
                request.hourOfDay(),
                request.observedSpeedKmh(),
                request.note(),
                request.source());
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        service.deleteObservation(id);
    }

    @PostMapping("/auto-match")
    public AutoMatchResult autoMatch() {
        return service.autoMatch();
    }

    public record AddObservationRequest(
            DayType dayType,
            int hourOfDay,
            double observedSpeedKmh,
            String note,
            String source) {
    }
}
