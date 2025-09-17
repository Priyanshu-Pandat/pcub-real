package com.pcub.WebSocket.config;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final DriverLocationHandler driverLocationHandler;
    private final UserLocationHandler userLocationHandler;

    public WebSocketConfig(DriverLocationHandler driverLocationHandler,
                           UserLocationHandler userLocationHandler) {
        this.driverLocationHandler = driverLocationHandler;
        this.userLocationHandler = userLocationHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler((WebSocketHandler) driverLocationHandler, "/ws/driver").setAllowedOrigins("*");
        registry.addHandler((WebSocketHandler) userLocationHandler, "/ws/user").setAllowedOrigins("*");
    }
}
