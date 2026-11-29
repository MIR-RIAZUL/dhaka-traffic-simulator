package edu.uiu.aoop.traffic.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.observer.SimulationListener;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** Observer implementation that broadcasts simulation snapshots to connected WebSocket clients each tick. */
@Component
public class WebSocketSimulationBroadcaster extends TextWebSocketHandler implements SimulationListener {

    private final Set<WebSocketSession> sessions = new CopyOnWriteArraySet<>();
    private final ObjectMapper objectMapper;
    private final SimulationEngine engine;

    public WebSocketSimulationBroadcaster(ObjectMapper objectMapper, SimulationEngine engine) {
        this.objectMapper = objectMapper;
        this.engine = engine;
        this.engine.addListener(this);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        sessions.add(session);
        String json = objectMapper.writeValueAsString(engine.getSnapshot());
        session.sendMessage(new TextMessage(json));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    @Override
    public void onSimulationTick(SimulationSnapshot snapshot) {
        if (sessions.isEmpty()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(snapshot);
            TextMessage message = new TextMessage(json);
            for (WebSocketSession session : sessions) {
                if (session.isOpen()) {
                    synchronized (session) {
                        session.sendMessage(message);
                    }
                } else {
                    sessions.remove(session);
                }
            }
        } catch (IOException ignored) {
            // Closed sessions are cleaned up on next tick.
        }
    }
}
