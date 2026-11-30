package com.jaesung.auction.config;

import com.jaesung.auction.websocket.StompAuthChannelInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // 접속 주소: ws://서버/ws  (개발 중에는 로컬 출처만 허용. 배포 시 Nginx 도메인으로 바꾼다)
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(
                        "http://localhost", "http://localhost:*",
                        "http://127.0.0.1", "http://127.0.0.1:*");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");   // 서버 -> 구독자 방향
        registry.setApplicationDestinationPrefixes("/app"); // 클라이언트 -> 서버 방향
        registry.setUserDestinationPrefix("/user");         // 특정 사용자에게만 보낼 때
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompAuthChannelInterceptor);
    }
}
