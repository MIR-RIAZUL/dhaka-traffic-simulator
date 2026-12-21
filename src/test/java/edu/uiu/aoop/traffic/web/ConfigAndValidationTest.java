package edu.uiu.aoop.traffic.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Phase 1 regression tests: config save/load must apply mixes, chaos,
 * profile/clock and speed (previously mixes were saved but never applied),
 * and invalid API input must return 400 instead of being silently coerced.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ConfigAndValidationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SimulationEngine engine;

    @AfterEach
    void restoreEngineDefaults() {
        engine.setTrafficMix(null);
        engine.setDriverMix(null);
        engine.setChaosLevel(60);
        engine.setSignalStrategy("FIXED");
        engine.setTrafficProfile(TrafficProfile.RUSH_HOUR);
        engine.setScenarios(Set.of(ScenarioType.NORMAL));
        engine.setSpeedMultiplier(1);
        engine.reset();
    }

    @Test
    void configLoadAppliesMixesChaosProfileClockAndSpeed() throws Exception {
        String body = """
                {
                  "name": "Phase1 completeness",
                  "signalStrategy": "ADAPTIVE",
                  "scenarios": "RAIN",
                  "spawnRate": 2.0,
                  "trafficMix": "MOTORBIKE:50,CAR:30,BUS:20",
                  "driverStyleMix": "AGGRESSIVE:70,RULE_FOLLOWING:20,CAUTIOUS:10",
                  "randomSeed": 7,
                  "chaosLevel": 33,
                  "trafficProfile": "TIME_OF_DAY",
                  "dayType": "FRIDAY",
                  "clockMinutesOfDay": 780,
                  "speedMultiplier": 2
                }
                """;
        String response = mockMvc.perform(post("/api/configs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(response).get("id").asLong();
        try {
            mockMvc.perform(post("/api/configs/" + id + "/load"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.strategyName").value("ADAPTIVE"))
                    .andExpect(jsonPath("$.chaosLevel").value(33))
                    .andExpect(jsonPath("$.speedMultiplier").value(2))
                    .andExpect(jsonPath("$.simClock").value("13:00"))
                    .andExpect(jsonPath("$.dayType").value("FRIDAY"));
            assertEquals(50.0, engine.getTrafficMix().get(VehicleType.MOTORBIKE));
            assertEquals(70.0, engine.getDriverMix().get("AGGRESSIVE"));
            assertEquals(7L, engine.getRandomSeed());
        } finally {
            mockMvc.perform(delete("/api/configs/" + id)).andExpect(status().isNoContent());
        }
    }

    @Test
    void invalidInputsReturn400() throws Exception {
        mockMvc.perform(post("/api/sim/speed").param("multiplier", "3"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/sim/strategy").param("type", "BOGUS"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/sim/clock").param("dayType", "WEEKDAY").param("hour", "99"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/sim/chaos").param("level", "101"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/sim/scenarios/toggle").param("type", "NOPE"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/configs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"bad\",\"trafficMix\":\"HOVERCRAFT:10\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/sim/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategyA\":\"BOGUS\",\"strategyB\":\"FIXED\"}"))
                .andExpect(status().isBadRequest());
        JsonNode error = objectMapper.readTree(mockMvc.perform(post("/api/sim/speed").param("multiplier", "3"))
                .andReturn().getResponse().getContentAsString());
        assertEquals("BAD_REQUEST", error.get("error").asText());
    }
}
