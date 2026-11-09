package com.hic.controller;

import com.hic.config.SessionCookies;
import com.hic.dto.*;
import com.hic.service.AuthService;
import com.hic.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/session")
@RequiredArgsConstructor
public class BrowserSessionController {
    private final AuthService authService;
    private final JwtUtil jwtUtil;

    @Value("${app.session.secure:false}")
    private boolean secure;

    @PostMapping("/login")
    public ResponseEntity<Session> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return establish(authService.login(request), http);
    }

    @PostMapping("/initial-setup")
    public ResponseEntity<Session> setup(@Valid @RequestBody InitialAdminSetupRequest request, HttpServletRequest http) {
        return establish(authService.completeInitialAdminSetup(request), http);
    }

    @GetMapping
    public ResponseEntity<Session> current(HttpServletRequest request) {
        String token = SessionCookies.token(request);
        UserDTO user = authService.getUserFromToken(token);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(session(token, user));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication authentication, HttpServletRequest request) {
        authService.revokeSessions(authentication.getName());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", 0, request).toString()).build();
    }

    private ResponseEntity<Session> establish(LoginResponse login, HttpServletRequest request) {
        String token = login.getToken();
        long lifetime = Math.max(0, (jwtUtil.extractExpiration(token).getTime() - System.currentTimeMillis()) / 1000);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(token, lifetime, request).toString())
                .body(session(token, login.getUser()));
    }

    private ResponseCookie cookie(String token, long lifetime, HttpServletRequest request) {
        return ResponseCookie.from(SessionCookies.NAME, token).httpOnly(true).secure(secure || request.isSecure())
                .sameSite("Strict").path("/api").maxAge(lifetime).build();
    }

    private Session session(String token, UserDTO user) {
        return new Session(user, jwtUtil.extractExpiration(token).getTime(), SessionCookies.csrf(token));
    }

    public record Session(UserDTO user, long expiresAt, String csrfToken) {}
}
