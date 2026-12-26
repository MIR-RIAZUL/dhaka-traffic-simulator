package edu.uiu.aoop.traffic.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** Prediction honesty: real weather parsing, calendar, no invented values. */
class PredictionHonestyTest {

    @Test
    void parsesOpenMeteoHourAndLabelsSource() throws Exception {
        var json = new ObjectMapper().readTree("""
                {"hourly":{"time":["2026-12-28T09:00","2026-12-28T10:00"],
                "temperature_2m":[24.5,25.0],"precipitation":[0.0,6.2],
                "precipitation_probability":[10,80],"weather_code":[1,63]}}
                """);
        var info = WeatherClient.parseHour(json, LocalDateTime.of(2026, 12, 28, 10, 0));
        assertTrue(info.available());
        assertEquals(6.2, info.precipitationMm(), 1e-9);
        assertEquals(80, info.precipitationProbabilityPercent());
        assertEquals("Rain", info.description());
        assertTrue(info.source().contains("Open-Meteo"));
    }

    @Test
    void outsideForecastWindowIsUnavailableNotInvented() throws Exception {
        var json = new ObjectMapper().readTree(
                "{\"hourly\":{\"time\":[\"2026-12-28T09:00\"]}}");
        var info = WeatherClient.parseHour(json, LocalDateTime.of(2027, 2, 1, 9, 0));
        assertFalse(info.available());
        assertEquals(null, info.precipitationMm());
    }

    @Test
    void bangladeshWeekendAndHolidaysClassify() {
        // 2026-12-25 is a Friday and Christmas: holiday wins.
        assertEquals("HOLIDAY", PredictionService.classifyDay(
                LocalDate.of(2026, 12, 25), BangladeshHolidays.holidayName(LocalDate.of(2026, 12, 25)).orElse(null)));
        // 2026-12-26 Saturday, 2026-12-27 Sunday (weekday in Bangladesh).
        assertEquals("WEEKEND", PredictionService.classifyDay(LocalDate.of(2026, 12, 26), null));
        assertEquals("WEEKDAY", PredictionService.classifyDay(LocalDate.of(2026, 12, 27), null));
        // 2027 gazette: Eid al-Fitr expected 10 Mar (not 20 Mar), Eid
        // al-Adha 17 May, Durga Puja Dashami 10 Oct.
        assertTrue(BangladeshHolidays.isApproximate(LocalDate.of(2027, 3, 10)));
        assertTrue(BangladeshHolidays.holidayName(LocalDate.of(2027, 3, 20)).isEmpty());
        assertTrue(BangladeshHolidays.holidayName(LocalDate.of(2027, 5, 17)).isPresent());
        assertTrue(BangladeshHolidays.holidayName(LocalDate.of(2027, 10, 10))
                .orElse("").contains("Durga Puja"));
    }

    @Test
    void profileSpeedFallsWithDemandAndCongestionBands() {
        assertTrue(PredictionService.profileSpeedKmh(1.1) < PredictionService.profileSpeedKmh(0.1));
        assertEquals("SEVERE", PredictionService.congestionLevel(7.0));
        assertEquals("LOW", PredictionService.congestionLevel(25.0));
        assertEquals("LOW", PredictionService.confidenceLabel(35));
    }
}
