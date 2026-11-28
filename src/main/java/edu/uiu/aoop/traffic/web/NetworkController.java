package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.model.RoadNetwork;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller exposing the loaded road network graph as JSON. */
@RestController
@RequestMapping("/api")
public class NetworkController {

    private final RoadNetwork roadNetwork;

    public NetworkController(RoadNetwork roadNetwork) {
        this.roadNetwork = roadNetwork;
    }

    @GetMapping("/network")
    public RoadNetwork network() {
        return roadNetwork;
    }
}
