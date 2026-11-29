package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Runs two headless simulation configurations with identical seed and duration for What-If comparison. */
@Service
public class SimulationComparator {

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;

    public SimulationComparator(RoadNetwork network, CoordinateConverter coordinateConverter) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
    }

    public ComparisonResult compare(
            String labelA,
            String strategyA,
            Set<ScenarioType> scenariosA,
            String labelB,
            String strategyB,
            Set<ScenarioType> scenariosB,
            double durationSeconds,
            long seed) {
        MetricsSnapshot metricsA = runHeadless(strategyA, scenariosA, durationSeconds, seed);
        MetricsSnapshot metricsB = runHeadless(strategyB, scenariosB, durationSeconds, seed);

        String summary = buildSummary(labelA, metricsA, labelB, metricsB);
        return new ComparisonResult(
                labelA, metricsA,
                labelB, metricsB,
                durationSeconds, seed, summary);
    }

    private MetricsSnapshot runHeadless(
            String strategy, Set<ScenarioType> scenarios, double durationSeconds, long seed) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, coordinateConverter, seed, strategy, scenarios);
        int totalTicks = Math.max(1, (int) Math.round(durationSeconds / SimulationEngine.FIXED_DT_SECONDS));
        for (int i = 0; i < totalTicks; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        return engine.getMetricsCollector().getLatest();
    }

    private static String buildSummary(
            String labelA, MetricsSnapshot a, String labelB, MetricsSnapshot b) {
        double speedDiff = b.avgSpeedKmh() - a.avgSpeedKmh();
        double waitDiff = a.avgWaitSeconds() - b.avgWaitSeconds();
        int throughputDiff = b.vehiclesCompleted() - a.vehiclesCompleted();

        String winner = (speedDiff > 0.3 || throughputDiff > 0) ? labelB : labelA;
        return String.format(
                "%s outperformed overall: %.1f vs %.1f km/h avg speed (%+.1f km/h), %.1fs vs %.1fs avg wait (%+.1fs saved), %d vs %d vehicles completed.",
                winner,
                b.avgSpeedKmh(), a.avgSpeedKmh(), speedDiff,
                b.avgWaitSeconds(), a.avgWaitSeconds(), waitDiff,
                b.vehiclesCompleted(), a.vehiclesCompleted());
    }

    public record ComparisonResult(
            String labelA,
            MetricsSnapshot metricsA,
            String labelB,
            MetricsSnapshot metricsB,
            double durationSeconds,
            long seed,
            String summary) {
    }
}
