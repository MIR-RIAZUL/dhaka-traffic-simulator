package edu.uiu.aoop.traffic.recommendation;

import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.prediction.PredictionService;
import edu.uiu.aoop.traffic.prediction.PredictionService.DemandEstimate;
import edu.uiu.aoop.traffic.prediction.TrafficException;
import edu.uiu.aoop.traffic.scenario.HartalScenario;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationComparator;
import edu.uiu.aoop.traffic.strategy.FixedTimeStrategy;
import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
import jakarta.annotation.PreDestroy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Green Light-style signal-timing recommendation.
 *
 * <p>Method: reuse the prediction demand estimate for the requested
 * date/time/exceptions, then test a modest set of candidate timing plans
 * (main/cross greens applied corridor-wide, green-wave offsets from
 * inter-junction distance / predicted speed) in parallel headless
 * simulations with identical deterministic seeds, warmup excluded from
 * measurement. Candidates are scored on speed, throughput, wait and jam
 * level. The current fixed plan is one of the candidates, so "no change"
 * can honestly win. Impact and emissions figures are labelled estimates
 * from the simulated comparison, not measured savings.
 *
 * <p>Candidates run on a dedicated optimiser pool ({@code sim-optimiser-N})
 * so a recommendation job waiting on its candidates can never deadlock the
 * shared job pool.
 */
@Service
public class RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);
    private static final long SEED = 42L;
    private static final double FREE_FLOW_KMH = 28.0;

    /** Candidate (mainGreen, crossGreen) plans; first entry is the current fixed plan. */
    private static final double[][] CANDIDATE_GREENS = {
        {44, 28}, {36, 24}, {52, 28}, {44, 36}, {60, 32}, {36, 32},
        {52, 36}, {64, 28}, {40, 24}, {48, 24}, {56, 40}, {44, 20}
    };

    private final PredictionService predictionService;
    private final SimulationComparator comparator;
    private final RoadNetwork network;
    private final ExecutorService optimiserPool;
    private final double warmupSeconds;
    private final double measureSeconds;

    public RecommendationService(
            PredictionService predictionService,
            SimulationComparator comparator,
            RoadNetwork network,
            @Value("${app.recommendation.worker-threads:4}") int workerThreads,
            @Value("${app.recommendation.warmup-seconds:60}") double warmupSeconds,
            @Value("${app.recommendation.measure-seconds:90}") double measureSeconds) {
        this.predictionService = predictionService;
        this.comparator = comparator;
        this.network = network;
        this.warmupSeconds = warmupSeconds;
        this.measureSeconds = measureSeconds;
        AtomicInteger sequence = new AtomicInteger(1);
        this.optimiserPool = Executors.newFixedThreadPool(
                Math.max(1, Math.min(8, workerThreads)),
                runnable -> {
                    Thread thread = new Thread(runnable, "sim-optimiser-" + sequence.getAndIncrement());
                    thread.setDaemon(true);
                    return thread;
                });
    }

    public record IntersectionPlan(
            String intersectionId,
            String name,
            double currentMainGreenSeconds,
            double currentCrossGreenSeconds,
            double recommendedMainGreenSeconds,
            double recommendedCrossGreenSeconds,
            double offsetSeconds,
            String reason) {
    }

    public record PredictedImpact(
            double travelTimeMinutesBefore,
            double travelTimeMinutesAfter,
            double delayReductionPercent,
            double stopsReductionPercent,
            double emissionsReductionPercent,
            String basis) {
    }

    public record StrategyComparison(
            String strategy,
            double avgSpeedKmh,
            double avgWaitSeconds,
            int vehiclesCompleted,
            int jamLevel) {
    }

    public record RecommendationResponse(
            String date,
            String time,
            String method,
            int candidatesTested,
            int confidencePercent,
            String explanation,
            List<IntersectionPlan> intersections,
            PredictedImpact predictedImpact,
            List<StrategyComparison> comparison) {
    }

    private record CandidateResult(
            double mainGreen,
            double crossGreen,
            Map<String, RecommendedSignalStrategy.Timing> plan,
            MetricsSnapshot metrics,
            double score) {
    }

    public RecommendationResponse recommend(LocalDate date, LocalTime time, Set<TrafficException> exceptions) {
        Set<TrafficException> active = exceptions == null ? Set.of() : exceptions;
        DemandEstimate estimate = predictionService.estimateDemand(date, time, active);
        Set<ScenarioType> scenarios = scenariosFor(active);
        double rawDemandFactor = estimate.profileDemandMultiplier() > 0.01
                ? estimate.demandMultiplier() / estimate.profileDemandMultiplier()
                : 1.0;
        // Hartal demand is already reduced once in the prediction estimate
        // (TrafficException.HARTAL demandFactor); the headless scenario would
        // apply its spawn multiplier again, so compensate to count it once.
        double adjustedDemandFactor = active.contains(TrafficException.HARTAL)
                ? rawDemandFactor / HartalScenario.SPAWN_MULTIPLIER
                : rawDemandFactor;
        final double demandFactor = Math.max(0.1, Math.min(2.0, adjustedDemandFactor));

        List<Intersection> intersections = network.getIntersections();
        Map<String, Double> cumulativeDistanceMeters = cumulativeDistances(intersections);
        double predictedSpeedMps = Math.max(1.0, estimate.predictedAvgSpeedKmh() / 3.6);

        // Evaluate candidates in parallel; identical seed/demand for fairness.
        List<Callable<CandidateResult>> tasks = new ArrayList<>();
        for (double[] greens : CANDIDATE_GREENS) {
            double main = greens[0];
            double cross = greens[1];
            Map<String, RecommendedSignalStrategy.Timing> plan =
                    buildPlan(intersections, cumulativeDistanceMeters, main, cross, predictedSpeedMps);
            tasks.add(() -> {
                MetricsSnapshot metrics = comparator.runHeadlessPlan(
                        estimate.engineDayType(), time.getHour(), time.getMinute(),
                        "FIXED", plan, scenarios, demandFactor,
                        warmupSeconds, measureSeconds, SEED);
                return new CandidateResult(main, cross, plan, metrics, score(metrics));
            });
        }
        List<CandidateResult> results = runParallel(tasks);
        CandidateResult fixed = results.get(0);
        CandidateResult best = results.stream()
                .max(java.util.Comparator.comparingDouble(CandidateResult::score))
                .orElse(fixed);

        MetricsSnapshot adaptive = comparator.runHeadlessPlan(
                estimate.engineDayType(), time.getHour(), time.getMinute(),
                "ADAPTIVE", null, scenarios, demandFactor,
                warmupSeconds, measureSeconds, SEED);

        boolean noChange = best == fixed || Math.abs(best.score() - fixed.score()) < 0.05;
        CandidateResult recommended = noChange ? fixed : best;

        List<IntersectionPlan> plans = new ArrayList<>();
        for (Intersection intersection : intersections) {
            RecommendedSignalStrategy.Timing timing = recommended.plan().get(intersection.getId());
            // "Current" is the fixed plan the candidates were compared
            // against (44s main / 28s cross total), not whatever strategy
            // happens to be live (adaptive defaults would mislabel it).
            double currentMain = FixedTimeStrategy.MAIN_GREEN_SEC;
            double currentCross = FixedTimeStrategy.CROSS_GREEN_SEC;
            plans.add(new IntersectionPlan(
                    intersection.getId(),
                    intersection.getName(),
                    round1(currentMain),
                    round1(currentCross),
                    round1(timing.mainGreenSeconds()),
                    round1(timing.crossGreenSeconds()),
                    round1(timing.offsetSeconds()),
                    reasonFor(intersection, timing, currentMain, currentCross, estimate, noChange)));
        }

        PredictedImpact impact = predictedImpact(fixed.metrics(), recommended.metrics());
        int confidence = Math.min(75, estimate.confidencePercent());
        if (estimate.insufficientData()) {
            confidence = Math.min(confidence, 45);
        }
        String explanation = buildExplanation(date, time, estimate, recommended, fixed, noChange, impact);
        String method = "Tested " + CANDIDATE_GREENS.length
                + " signal timing plans in parallel headless simulations (seed " + SEED
                + ", " + (int) warmupSeconds + "s warmup excluded, " + (int) measureSeconds
                + "s measured) at the predicted demand for this date/time"
                + (active.isEmpty() ? "" : " with exceptions " + active)
                + "; scored on average speed, throughput, wait and jam level. "
                + "Green-wave offsets = distance from Farmgate / predicted speed. "
                + "Impact figures are simulated estimates, not measured savings.";
        return new RecommendationResponse(
                date.toString(),
                String.format("%02d:%02d", time.getHour(), time.getMinute()),
                method,
                CANDIDATE_GREENS.length,
                confidence,
                explanation,
                List.copyOf(plans),
                impact,
                List.of(
                        comparison("FIXED", fixed.metrics()),
                        comparison("ADAPTIVE", adaptive),
                        comparison("RECOMMENDED", recommended.metrics())));
    }

    /**
     * Candidate score (higher is better). Weights are a documented modelling
     * choice: speed dominates, throughput and jam/wait break ties.
     */
    static double score(MetricsSnapshot metrics) {
        return metrics.avgSpeedKmh()
                + 0.02 * metrics.vehiclesCompleted()
                - 0.05 * metrics.avgWaitSeconds()
                - 0.03 * metrics.jamLevel();
    }

    private Map<String, RecommendedSignalStrategy.Timing> buildPlan(
            List<Intersection> intersections,
            Map<String, Double> cumulativeDistanceMeters,
            double mainGreen,
            double crossGreen,
            double predictedSpeedMps) {
        double cycle = mainGreen + crossGreen + 12.0; // 4 directions x (2s yellow + 1s all-red)
        Map<String, RecommendedSignalStrategy.Timing> plan = new LinkedHashMap<>();
        for (Intersection intersection : intersections) {
            double travelSeconds = cumulativeDistanceMeters.getOrDefault(intersection.getId(), 0.0)
                    / predictedSpeedMps;
            double offset = travelSeconds % cycle;
            plan.put(intersection.getId(),
                    new RecommendedSignalStrategy.Timing(mainGreen, crossGreen, round1(offset)));
        }
        return plan;
    }

    /** Cumulative corridor distance from the first junction, by node geometry. */
    private Map<String, Double> cumulativeDistances(List<Intersection> intersections) {
        Map<String, Double> distances = new LinkedHashMap<>();
        Node previous = null;
        double cumulative = 0.0;
        for (Intersection intersection : intersections) {
            Node node = network.getNode(intersection.getNodeId()).orElse(null);
            if (node != null && previous != null) {
                cumulative += Math.hypot(node.getX() - previous.getX(), node.getY() - previous.getY());
            }
            distances.put(intersection.getId(), cumulative);
            if (node != null) {
                previous = node;
            }
        }
        return distances;
    }

    private List<CandidateResult> runParallel(List<Callable<CandidateResult>> tasks) {
        List<Future<CandidateResult>> futures = new ArrayList<>(tasks.size());
        try {
            for (Callable<CandidateResult> task : tasks) {
                futures.add(optimiserPool.submit(task));
            }
            List<CandidateResult> results = new ArrayList<>(futures.size());
            for (Future<CandidateResult> future : futures) {
                results.add(future.get());
            }
            return results;
        } catch (InterruptedException e) {
            // Job cancelled/timed out: stop candidate simulations too,
            // not just the waiting thread.
            futures.forEach(future -> future.cancel(true));
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Recommendation optimisation interrupted", e);
        } catch (Exception e) {
            futures.forEach(future -> future.cancel(true));
            log.error("Recommendation candidate evaluation failed", e);
            throw new IllegalStateException("Recommendation optimisation failed: " + e.getMessage(), e);
        }
    }

    private PredictedImpact predictedImpact(MetricsSnapshot before, MetricsSnapshot after) {
        double corridorKm = corridorLengthKm();
        double beforeMinutes = corridorKm / Math.max(1.0, before.avgSpeedKmh()) * 60.0;
        double afterMinutes = corridorKm / Math.max(1.0, after.avgSpeedKmh()) * 60.0;
        double freeFlowMinutes = corridorKm / FREE_FLOW_KMH * 60.0;
        double delayBefore = Math.max(0.01, beforeMinutes - freeFlowMinutes);
        double delayAfter = Math.max(0.0, afterMinutes - freeFlowMinutes);
        double delayReduction = clampPercent((delayBefore - delayAfter) / delayBefore * 100.0);

        // Stops proxy: hard-braking events per completed vehicle in the
        // measurement window (the simulator does not count full stops).
        double stopsBefore = stopsProxy(before);
        double stopsAfter = stopsProxy(after);
        double stopsReduction = stopsBefore > 0.001
                ? clampPercent((stopsBefore - stopsAfter) / stopsBefore * 100.0)
                : 0.0;

        // Emissions estimate (documented simple model): CO2 index per trip
        // grows with travel time (idling/crawling) and stop-start events.
        // index = minutes * (1 + stopsProxy). Only the % change is reported.
        double emissionsBefore = beforeMinutes * (1.0 + stopsBefore);
        double emissionsAfter = afterMinutes * (1.0 + stopsAfter);
        double emissionsReduction = emissionsBefore > 0.001
                ? clampPercent((emissionsBefore - emissionsAfter) / emissionsBefore * 100.0)
                : 0.0;

        return new PredictedImpact(
                round1(beforeMinutes),
                round1(afterMinutes),
                round1(delayReduction),
                round1(stopsReduction),
                round1(emissionsReduction),
                "Simulated comparison (recommended vs current fixed plan, same seed/demand). "
                        + "Stops = hard-braking events per completed vehicle (proxy; full stops are not counted). "
                        + "Emissions = simple index from travel time and stop-start proxy, labelled estimate.");
    }

    private static double stopsProxy(MetricsSnapshot metrics) {
        return (double) metrics.hardBrakingCount() / Math.max(1, metrics.vehiclesCompleted());
    }

    private double corridorLengthKm() {
        double meters = 0.0;
        for (String roadId : List.of("R_MAIN_SB_1", "R_MAIN_SB_2", "R_MAIN_SB_3")) {
            meters += network.getRoad(roadId).map(road -> road.getLengthMeters()).orElse(0.0);
        }
        return meters > 100.0 ? meters / 1000.0 : 2.6;
    }

    private static StrategyComparison comparison(String strategy, MetricsSnapshot metrics) {
        return new StrategyComparison(
                strategy,
                round1(metrics.avgSpeedKmh()),
                round1(metrics.avgWaitSeconds()),
                metrics.vehiclesCompleted(),
                metrics.jamLevel());
    }

    private String reasonFor(
            Intersection intersection,
            RecommendedSignalStrategy.Timing timing,
            double currentMain,
            double currentCross,
            DemandEstimate estimate,
            boolean noChange) {
        if (noChange) {
            return "Current timings already scored best in simulation at the predicted demand; "
                    + "offset set for green-wave progression from Farmgate.";
        }
        StringBuilder reason = new StringBuilder();
        if (timing.mainGreenSeconds() > currentMain) {
            reason.append("Longer main-corridor green to clear the predicted ")
                    .append(estimate.dayType().toLowerCase())
                    .append(" demand (predicted speed ")
                    .append(round1(estimate.predictedAvgSpeedKmh()))
                    .append(" km/h). ");
        } else if (timing.mainGreenSeconds() < currentMain) {
            reason.append("Shorter main green: predicted demand does not need the current long green, "
                    + "so cross traffic waits less. ");
        } else {
            reason.append("Main green unchanged. ");
        }
        if (timing.crossGreenSeconds() != currentCross) {
            reason.append("Cross green adjusted to ")
                    .append(round1(timing.crossGreenSeconds()))
                    .append("s to balance side-road queues. ");
        }
        reason.append("Offset ")
                .append(round1(timing.offsetSeconds()))
                .append("s so a platoon from Farmgate at the predicted speed arrives on green.");
        return reason.toString();
    }

    private String buildExplanation(
            LocalDate date,
            LocalTime time,
            DemandEstimate estimate,
            CandidateResult recommended,
            CandidateResult fixed,
            boolean noChange,
            PredictedImpact impact) {
        String when = date + " " + String.format("%02d:%02d", time.getHour(), time.getMinute());
        if (noChange) {
            return "For " + when + " (" + estimate.dayType().toLowerCase()
                    + ", predicted speed " + round1(estimate.predictedAvgSpeedKmh())
                    + " km/h), the current fixed timings already performed best among the plans tested, "
                    + "so no green-time change is recommended. Green-wave offsets are still provided.";
        }
        return "For " + when + " (" + estimate.dayType().toLowerCase()
                + ", predicted speed " + round1(estimate.predictedAvgSpeedKmh())
                + " km/h), a " + round1(recommended.mainGreen()) + "s main / "
                + round1(recommended.crossGreen()) + "s cross plan with green-wave offsets "
                + "scored best in simulation: corridor travel time "
                + impact.travelTimeMinutesBefore() + " -> " + impact.travelTimeMinutesAfter()
                + " minutes (simulated estimate), with average speed "
                + round1(fixed.metrics().avgSpeedKmh()) + " -> "
                + round1(recommended.metrics().avgSpeedKmh()) + " km/h in the test runs.";
    }

    /** Maps prediction exceptions to simulator scenarios (proxies labelled in method text). */
    static Set<ScenarioType> scenariosFor(Set<TrafficException> exceptions) {
        Set<ScenarioType> scenarios = EnumSet.noneOf(ScenarioType.class);
        for (TrafficException exception : exceptions) {
            switch (exception) {
                case RAIN -> scenarios.add(ScenarioType.RAIN);
                case WATERLOGGING -> scenarios.add(ScenarioType.WATERLOGGING);
                case HARTAL -> scenarios.add(ScenarioType.HARTAL);
                case VIP_CLOSURE -> scenarios.add(ScenarioType.VIP_CLOSURE);
                // No dedicated accident/roadwork scenario: lane-blockage and
                // encroachment scenarios are the closest existing proxies.
                case ACCIDENT -> scenarios.add(ScenarioType.BROKEN_DOWN_BUS);
                case ROADWORK -> scenarios.add(ScenarioType.ENCROACHMENT);
            }
        }
        if (scenarios.isEmpty()) {
            scenarios.add(ScenarioType.NORMAL);
        }
        return scenarios;
    }

    private static double clampPercent(double value) {
        return Math.max(-100.0, Math.min(100.0, value));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    @PreDestroy
    public void shutdown() {
        optimiserPool.shutdownNow();
    }
}
