package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for controlling simulation playback, speed, and signal strategy. */
@RestController
@RequestMapping("/api/sim")
public class SimulationController {

    private final SimulationEngine engine;

    public SimulationController(SimulationEngine engine) {
        this.engine = engine;
    }

    @PostMapping("/start")
    public SimulationSnapshot start() {
        engine.start();
        return engine.getSnapshot();
    }

    @PostMapping("/pause")
    public SimulationSnapshot pause() {
        engine.pause();
        return engine.getSnapshot();
    }

    @PostMapping("/reset")
    public SimulationSnapshot reset() {
        engine.reset();
        return engine.getSnapshot();
    }

    @PostMapping("/speed")
    public SimulationSnapshot speed(@RequestParam(defaultValue = "1") int multiplier) {
        engine.setSpeedMultiplier(multiplier);
        return engine.getSnapshot();
    }

    @PostMapping("/strategy")
    public SimulationSnapshot strategy(@RequestParam(defaultValue = "FIXED") String type) {
        engine.setSignalStrategy(type);
        return engine.getSnapshot();
    }

    @GetMapping("/state")
    public SimulationSnapshot state() {
        return engine.getSnapshot();
    }
}
