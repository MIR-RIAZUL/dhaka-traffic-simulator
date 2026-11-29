package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.model.RoadNetwork;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller exposing the loaded road network graph, scenes, and offline vector GeoJSON. */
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

    @GetMapping(value = "/scenes", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> scenes() throws IOException {
        ClassPathResource res = new ClassPathResource("network/scenes.json");
        if (!res.exists()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("{}");
        }
        return ResponseEntity.ok(res.getContentAsString(StandardCharsets.UTF_8));
    }

    @GetMapping(value = "/scenes/{id}/geojson", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> sceneGeoJson(@PathVariable String id) throws IOException {
        String safeId = id.replaceAll("[^a-zA-Z0-9_-]", "");
        ClassPathResource res = new ClassPathResource("network/scenes/" + safeId + ".geojson");
        if (!res.exists()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("{\"type\":\"FeatureCollection\",\"features\":[]}");
        }
        return ResponseEntity.ok(res.getContentAsString(StandardCharsets.UTF_8));
    }
}
