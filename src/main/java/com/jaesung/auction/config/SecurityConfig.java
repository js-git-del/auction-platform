package com.jaesung.auction.config;

import com.jaesung.auction.auth.JwtAuthenticationFilter;
import com.jaesung.auction.auth.JwtProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtProvider jwtProvider) throws Exception {
        http
                .csrf(csrf -> csrf.disable())                 // 쿠키 세션을 쓰지 않으므로 불필요
                .formLogin(form -> form.disable())            // 기본 로그인 화면 사용 안 함
                .httpBasic(basic -> basic.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()   // 가입·로그인은 누구나
                        .requestMatchers(HttpMethod.GET, "/api/auctions", "/api/auctions/**").permitAll() // 경매 조회는 누구나
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll() // API 문서 (운영에서는 제한)
                        .requestMatchers("/ws/**").permitAll()          // WebSocket 핸드셰이크 (JWT는 STOMP CONNECT에서 검증)
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/login.html", "/new.html", "/auction.html",
                                "/css/**", "/js/**", "/favicon.ico").permitAll() // 화면(정적 파일). 데이터는 위의 API 규칙으로 보호된다
                        .requestMatchers(HttpMethod.GET, "/bid-test.html").permitAll() // 개발용 테스트 페이지
                        .anyRequest().authenticated())                 // 나머지는 토큰 필요
                // 로그인 필터 앞에서 JWT를 먼저 확인
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
