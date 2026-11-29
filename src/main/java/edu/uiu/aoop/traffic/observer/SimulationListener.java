package edu.uiu.aoop.traffic.observer;

import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;

/** Observer pattern interface notified on every simulation tick with the latest world snapshot. */
public interface SimulationListener {

    void onSimulationTick(SimulationSnapshot snapshot);
}
