package edu.uiu.aoop.traffic.live;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for live traffic data and auto-calibration.
 */
@RestController
@RequestMapping("/api/live")
public class LiveTrafficController {

    private final LiveTrafficService liveTrafficService;
    private final AutoCalibrationService autoCalibrationService;

    public LiveTrafficController(LiveTrafficService liveTrafficService,
                                 AutoCalibrationService autoCalibrationService) {
        this.liveTrafficService = liveTrafficService;
        this.autoCalibrationService = autoCalibrationService;
    }

    /** GET /api/live — returns latest live traffic data snapshot. */
    @GetMapping
    public LiveTrafficSnapshot getLiveData() {
        return liveTrafficService.getLatest();
    }

    /** POST /api/live/poll — force an immediate poll (admin/debug). */
    @PostMapping("/poll")
    public LiveTrafficSnapshot forcePoll() {
        liveTrafficService.poll();
        return liveTrafficService.getLatest();
    }

    /** POST /api/live/match — run auto-calibration to match live corridor speed. */
    @PostMapping("/match")
    public AutoCalibrationService.CalibrationResult matchToLive() {
        return autoCalibrationService.calibrateToLive();
    }

    /** POST /api/live/auto-match — enable or disable 10-minute auto-matching. */
    @PostMapping("/auto-match")
    public Map<String, Boolean> setAutoMatch(@RequestParam boolean enabled) {
        autoCalibrationService.setAutoMatchEnabled(enabled);
        return Map.of("autoMatchEnabled", autoCalibrationService.isAutoMatchEnabled());
    }

    /** GET /api/live/calibration — get last calibration result. */
    @GetMapping("/calibration")
    public AutoCalibrationService.CalibrationResult getCalibration() {
        return autoCalibrationService.getLastResult();
    }
}
