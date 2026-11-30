package com.jaesung.auction.websocket;

import com.jaesung.auction.auth.AuthUser;
import com.jaesung.auction.auth.JwtProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * STOMP CONNECT 프레임의 Authorization 헤더(Bearer JWT)를 검증한다.
 * 통과하면 세션에 사용자를 붙이고, 이후 SEND/SUBSCRIBE는 같은 세션이라 다시 검증하지 않는다.
 * 토큰이 없거나 틀리면 예외를 던져 STOMP ERROR 프레임과 함께 연결이 끊긴다.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER = "Bearer ";

    private final JwtProvider jwtProvider;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || !StompCommand.CONNECT.equals(accessor.getCommand())) {
            return message;
        }

        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith(BEARER)) {
            throw new MessageDeliveryException("인증 토큰이 필요합니다.");
        }
        try {
            Claims claims = jwtProvider.parse(header.substring(BEARER.length()));
            AuthUser user = new AuthUser(Long.valueOf(claims.getSubject()), claims.get("username", String.class));
            accessor.setUser(new StompUser(user));
        } catch (JwtException | IllegalArgumentException e) {
            throw new MessageDeliveryException("유효하지 않은 토큰입니다.");
        }
        return message;
    }
}
