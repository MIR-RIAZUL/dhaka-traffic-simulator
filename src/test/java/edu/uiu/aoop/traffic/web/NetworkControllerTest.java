package edu.uiu.aoop.traffic.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class NetworkControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getNetworkReturns200WithRealCorridorData() throws Exception {
        mockMvc.perform(get("/api/network"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(14))
                .andExpect(jsonPath("$.roads.length()").value(26))
                .andExpect(jsonPath("$.intersections.length()").value(4))
                .andExpect(jsonPath("$.intersections[0].name").value("Farmgate"))
                .andExpect(jsonPath("$.intersections[0].hasSignal").value(true))
                .andExpect(jsonPath("$.intersections[0].controlType").value("HYBRID"))
                .andExpect(jsonPath("$.intersections[0].dataConfidence").value("MEDIUM"));
    }
}
