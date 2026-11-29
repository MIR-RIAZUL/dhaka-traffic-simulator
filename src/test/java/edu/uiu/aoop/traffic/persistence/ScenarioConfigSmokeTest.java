package edu.uiu.aoop.traffic.persistence;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ScenarioConfigSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void saveListLoadAndDeleteScenarioConfig() throws Exception {
        String body = """
                {
                  "name": "Monsoon Adaptive Test",
                  "signalStrategy": "ADAPTIVE",
                  "scenarios": "RAIN,RUSH_HOUR",
                  "spawnRate": 2.4,
                  "randomSeed": 99
                }
                """;

        String response = mockMvc.perform(post("/api/configs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Monsoon Adaptive Test"))
                .andExpect(jsonPath("$.signalStrategy").value("ADAPTIVE"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode created = objectMapper.readTree(response);
        long id = created.get("id").asLong();

        mockMvc.perform(get("/api/configs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists());

        mockMvc.perform(post("/api/configs/" + id + "/load"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategyName").value("ADAPTIVE"));

        mockMvc.perform(delete("/api/configs/" + id))
                .andExpect(status().isNoContent());
    }
}
