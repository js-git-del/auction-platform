package com.jaesung.auction.user;

import com.jaesung.auction.auth.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "사용자", description = "내 정보")
@RestController
public class UserController {

    /** JWT 인증이 동작하는지 확인하는 용도. 토큰 없이 호출하면 401. */
    @Operation(summary = "내 정보", description = "토큰이 유효하면 id와 username을 돌려준다. 토큰이 없으면 401")
    @GetMapping("/api/me")
    public AuthUser me(@AuthenticationPrincipal AuthUser user) {
        return user;
    }
}
