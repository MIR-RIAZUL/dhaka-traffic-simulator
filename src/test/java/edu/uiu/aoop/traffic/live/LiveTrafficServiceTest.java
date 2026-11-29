package edu.uiu.aoop.traffic.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

class LiveTrafficServiceTest {

    private static final String SAMPLE_TOMTOM_JSON = """
            {
              "flowSegmentData": {
                "frc": "FRC2",
                "currentSpeed": 12,
                "freeFlowSpeed": 45,
                "currentTravelTime": 180,
                "freeFlowTravelTime": 48,
                "confidence": 0.94,
                "roadClosure": false
              }
            }
            """;

    @Test
    @SuppressWarnings("unchecked")
    void parsesTomTomFlowSegmentResponseAndComputesCorridorMetrics() throws Exception {
        HttpClient mockClient = mock(HttpClient.class);
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.statusCode()).thenReturn(200);
        when(mockResponse.body()).thenReturn(SAMPLE_TOMTOM_JSON);
        when(mockClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(mockResponse);

        LiveTrafficService service = new LiveTrafficService(mockClient, "test-api-key");
        service.poll();

        LiveTrafficSnapshot snapshot = service.getLatest();
        assertTrue(snapshot.configured());
        assertEquals("OK", snapshot.status());
        assertEquals(CorridorStretch.values().length, snapshot.stretches().size());
        assertEquals(12.0, snapshot.corridorAvgSpeedKmh(), 0.01);
        assertEquals(45.0, snapshot.corridorFreeFlowSpeedKmh(), 0.01);
        assertEquals(6, snapshot.requestsToday());

        LiveTrafficSnapshot.StretchData first = snapshot.stretches().get(0);
        assertEquals(12.0, first.currentSpeedKmh(), 0.01);
        assertEquals(45.0, first.freeFlowSpeedKmh(), 0.01);
        assertEquals(180.0, first.currentTravelTimeSeconds(), 0.01);
        assertEquals(48.0, first.freeFlowTravelTimeSeconds(), 0.01);
        assertEquals(0.94, first.confidence(), 0.001);
        assertFalse(first.roadClosure());
    }
}
