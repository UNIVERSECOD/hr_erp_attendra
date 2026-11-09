package com.hic.controller;

import com.hic.config.SessionCookies;
import com.hic.dto.LoginRequest;
import com.hic.dto.LoginResponse;
import com.hic.service.AuthService;
import com.hic.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.util.Date;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BrowserSessionControllerTest {
    @Test void browserLoginReturnsOnlyMetadataAndHttpOnlyCookie() {
        var auth = mock(AuthService.class);
        var jwt = mock(JwtUtil.class);
        when(auth.login(any())).thenReturn(new LoginResponse("private-token", "private-refresh", null));
        when(jwt.extractExpiration("private-token")).thenReturn(new Date(System.currentTimeMillis() + 1800000));
        var controller = new BrowserSessionController(auth, jwt);
        var request = new MockHttpServletRequest(); request.setSecure(true);
        var response = controller.login(new LoginRequest(), request);
        assertThat(response.getHeaders().getFirst("Set-Cookie"))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().csrfToken()).isEqualTo(SessionCookies.csrf("private-token"));
        assertThat(response.getBody().toString()).doesNotContain("private-token", "private-refresh");
    }
    @Test void logoutRevokesServerSessionsAndExpiresCookie() {
        var auth = mock(AuthService.class);
        var controller = new BrowserSessionController(auth, mock(JwtUtil.class));
        var response = controller.logout(new UsernamePasswordAuthenticationToken("hr", null), new MockHttpServletRequest());
        verify(auth).revokeSessions("hr");
        assertThat(response.getHeaders().getFirst("Set-Cookie")).contains("Max-Age=0");
    }
}
