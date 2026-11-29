package edu.uiu.aoop.traffic.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter.PointMeters;
import org.junit.jupiter.api.Test;

class CoordinateConverterTest {

    @Test
    void projectsOriginToZeroAndPlacesNorthAboveSouth() {
        CoordinateConverter converter = new CoordinateConverter(23.7500, 90.3930);

        PointMeters origin = converter.project(23.7500, 90.3930);
        assertEquals(0.0, origin.x(), 1e-6);
        assertEquals(0.0, origin.y(), 1e-6);

        PointMeters farmgate = converter.project(23.75847, 90.38994);
        PointMeters shahbag = converter.project(23.73818, 90.39590);

        assertTrue(farmgate.y() < shahbag.y(), "North (Farmgate) must have smaller y than South (Shahbag)");
        assertTrue(farmgate.x() < shahbag.x(), "Farmgate is slightly west of Shahbag");

        double distance = Math.hypot(shahbag.x() - farmgate.x(), shahbag.y() - farmgate.y());
        assertEquals(2337.0, distance, 40.0);
    }
}
