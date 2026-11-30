package com.jaesung.auction.websocket;

import com.jaesung.auction.auth.AuthUser;

import java.security.Principal;

/**
 * WebSocket 세션에 붙는 "누구인가".
 * getName()은 사용자 id 문자열이고, /user/queue/... 로 특정 사용자에게 보낼 때 이 값으로 찾는다.
 */
public record StompUser(AuthUser user) implements Principal {

    @Override
    public String getName() {
        return String.valueOf(user.id());
    }
}
