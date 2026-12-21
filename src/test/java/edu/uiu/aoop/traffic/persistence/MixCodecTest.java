package edu.uiu.aoop.traffic.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MixCodecTest {

    @Test
    void trafficMixRoundTrips() {
        Map<VehicleType, Double> mix = MixCodec.parseTrafficMix("MOTORBIKE:50,CAR:30,BUS:20");
        assertEquals(50.0, mix.get(VehicleType.MOTORBIKE));
        assertEquals(mix, MixCodec.parseTrafficMix(MixCodec.formatTrafficMix(mix)));
    }

    @Test
    void driverMixRoundTrips() {
        Map<String, Double> mix = MixCodec.parseDriverMix("AGGRESSIVE:70,RULE_FOLLOWING:20,CAUTIOUS:10");
        assertEquals(70.0, mix.get("AGGRESSIVE"));
        assertEquals(mix, MixCodec.parseDriverMix(MixCodec.formatDriverMix(mix)));
    }

    @Test
    void invalidMixesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> MixCodec.parseTrafficMix("HOVERCRAFT:10"));
        assertThrows(IllegalArgumentException.class, () -> MixCodec.parseTrafficMix("CAR:-5"));
        assertThrows(IllegalArgumentException.class, () -> MixCodec.parseTrafficMix("CAR:0"));
        assertThrows(IllegalArgumentException.class, () -> MixCodec.parseDriverMix("RECKLESS:100"));
        assertThrows(IllegalArgumentException.class, () -> MixCodec.parseDriverMix(""));
    }
}
