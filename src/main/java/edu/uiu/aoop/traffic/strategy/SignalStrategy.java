package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import java.util.Map;

/** Strategy pattern interface for controlling intersection signal phase transitions. */
public interface SignalStrategy {

    String getName();

    void update(TrafficSignal signal, double dt, Map<String, Integer> queueCountsByApproach);
}
