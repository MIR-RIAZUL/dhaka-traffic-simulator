package edu.uiu.aoop.traffic.config;

import edu.uiu.aoop.traffic.web.WebSocketSimulationBroadcaster;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Registers the WebSocket endpoint for live simulation state broadcasts. */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final WebSocketSimulationBroadcaster broadcaster;

    public WebSocketConfig(WebSocketSimulationBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(broadcaster, "/ws/simulation").setAllowedOriginPatterns("*");
    }
}
