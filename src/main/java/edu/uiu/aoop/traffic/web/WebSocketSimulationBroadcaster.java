package edu.uiu.aoop.traffic.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.observer.SimulationListener;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArraySet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Broadcasts simulation snapshots to WebSocket clients from a dedicated
 * broadcaster thread.
 *
 * <p>Threading design: the engine thread only <em>enqueues</em> the immutable
 * snapshot into a small bounded queue (non-blocking, so a slow client can
 * never stall the simulation). If the queue is full, stale frames are
 * dropped/coalesced in favour of the newest one — for a live map, the latest
 * state matters, not every intermediate frame. Serialisation and socket
 * writes happen on the {@code ws-broadcaster} thread, and each client is
 * isolated: one client's IOException removes that client and does not skip
 * the remaining clients.
 */
@Component
public class WebSocketSimulationBroadcaster extends TextWebSocketHandler implements SimulationListener {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSimulationBroadcaster.class);
    private static final int QUEUE_CAPACITY = 2;

    private final Set<WebSocketSession> sessions = new CopyOnWriteArraySet<>();
    private final BlockingQueue<SimulationSnapshot> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final ObjectMapper objectMapper;
    private final SimulationEngine engine;
    private volatile boolean running = false;
    private Thread broadcasterThread;

    @Autowired
    public WebSocketSimulationBroadcaster(ObjectMapper objectMapper, SimulationEngine engine) {
        this.objectMapper = objectMapper;
        this.engine = engine;
        if (engine != null) {
            engine.addListener(this);
        }
    }

    /** Test-friendly constructor without a live engine. */
    WebSocketSimulationBroadcaster(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    @PostConstruct
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        broadcasterThread = new Thread(this::broadcastLoop, "ws-broadcaster");
        broadcasterThread.setDaemon(true);
        broadcasterThread.start();
    }

    @PreDestroy
    public synchronized void stop() {
        running = false;
        if (broadcasterThread != null) {
            broadcasterThread.interrupt();
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        if (engine != null) {
            enqueue(engine.getSnapshot());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    @Override
    public void onSimulationTick(SimulationSnapshot snapshot) {
        if (!sessions.isEmpty()) {
            enqueue(snapshot);
        }
    }

    /**
     * Non-blocking publish with coalescing: if the queue is full, drop the
     * oldest (stale) frame so the newest state is what gets sent.
     */
    void enqueue(SimulationSnapshot snapshot) {
        while (!queue.offer(snapshot)) {
            queue.poll(); // discard stale frame
        }
    }

    int queueSize() {
        return queue.size();
    }

    int sessionCount() {
        return sessions.size();
    }

    void registerSession(WebSocketSession session) {
        sessions.add(session);
    }

    private void broadcastLoop() {
        while (running) {
            SimulationSnapshot snapshot;
            try {
                snapshot = queue.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            // Coalesce: if newer frames queued while we were sending, skip
            // straight to the newest.
            SimulationSnapshot newer;
            while ((newer = queue.poll()) != null) {
                snapshot = newer;
            }
            broadcast(snapshot);
        }
    }

    private void broadcast(SimulationSnapshot snapshot) {
        String json;
        try {
            json = objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.warn("Failed to serialise simulation snapshot", e);
            return;
        }
        TextMessage message = new TextMessage(json);
        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                sessions.remove(session);
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(message);
                }
            } catch (Exception e) {
                // Per-client isolation: drop the broken client, keep sending
                // to everyone else.
                log.debug("Removing WebSocket session {} after send failure", session.getId(), e);
                sessions.remove(session);
                try {
                    session.close();
                } catch (Exception closeFailure) {
                    log.debug("Failed to close broken WebSocket session {}", session.getId(), closeFailure);
                }
            }
        }
    }
}
