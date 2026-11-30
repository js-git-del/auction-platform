package com.jaesung.auction.websocket;

import com.jaesung.auction.auth.JwtProvider;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spring 서버 없이 CONNECT 프레임 인증만 검증한다. */
class StompAuthChannelInterceptorTest {

    private final JwtProvider jwtProvider =
            new JwtProvider(Encoders.BASE64.encode(Jwts.SIG.HS512.key().build().getEncoded()), 60_000L);
    private final StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(jwtProvider);

    private StompHeaderAccessor connectFrame(String authorization) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        if (authorization != null) {
            accessor.addNativeHeader("Authorization", authorization);
        }
        accessor.setLeaveMutable(true);
        return accessor;
    }

    private Message<byte[]> message(StompHeaderAccessor accessor) {
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void 유효한_토큰이면_세션에_사용자가_붙는다() {
        String token = jwtProvider.createToken(7L, "tester");
        StompHeaderAccessor accessor = connectFrame("Bearer " + token);

        interceptor.preSend(message(accessor), null);

        assertThat(accessor.getUser()).isInstanceOf(StompUser.class);
        StompUser user = (StompUser) accessor.getUser();
        assertThat(user.user().id()).isEqualTo(7L);
        assertThat(user.user().username()).isEqualTo("tester");
        assertThat(user.getName()).isEqualTo("7");
    }

    @Test
    void 토큰이_없으면_거부한다() {
        assertThatThrownBy(() -> interceptor.preSend(message(connectFrame(null)), null))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void Bearer_형식이_아니면_거부한다() {
        assertThatThrownBy(() -> interceptor.preSend(message(connectFrame("Token abc")), null))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void 위조된_토큰이면_거부한다() {
        JwtProvider other =
                new JwtProvider(Encoders.BASE64.encode(Jwts.SIG.HS512.key().build().getEncoded()), 60_000L);
        String forged = other.createToken(7L, "tester");

        assertThatThrownBy(() -> interceptor.preSend(message(connectFrame("Bearer " + forged)), null))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void CONNECT가_아닌_프레임은_그대로_통과시킨다() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setLeaveMutable(true);
        Message<byte[]> message = message(accessor);

        assertThat(interceptor.preSend(message, null)).isSameAs(message);
    }
}
