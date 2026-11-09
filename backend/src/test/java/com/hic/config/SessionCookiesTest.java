package com.hic.config;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;

class SessionCookiesTest {
    @Test void rejectsCookieWritesWithoutSessionBoundCsrfEvenWithBearerHeader() {
        var request = new MockHttpServletRequest("POST", "/api/employees");
        request.setCookies(new Cookie(SessionCookies.NAME, "session-a"));
        request.addHeader("Authorization", "Bearer other-session");
        assertThat(SessionCookies.permits(request)).isFalse();
        request.addHeader("X-CSRF-Token", SessionCookies.csrf("session-b"));
        assertThat(SessionCookies.permits(request)).isFalse();
    }
    @Test void acceptsMatchingCsrfForMultipartUploadAndPreservesBearerClients() {
        var request = new MockHttpServletRequest("PUT", "/api/employees/5/face");
        assertThat(SessionCookies.permits(request)).isTrue();
        request.setCookies(new Cookie(SessionCookies.NAME, "session-a"));
        request.addHeader("X-CSRF-Token", SessionCookies.csrf("session-a"));
        assertThat(SessionCookies.permits(request)).isTrue();
    }
    @Test void browserLoginRejectsCrossSiteFormAndAllowsLoginAfterSessionExpiry() {
        var request = new MockHttpServletRequest("POST", "/api/auth/session/login");
        assertThat(SessionCookies.permits(request)).isFalse();
        request.setCookies(new Cookie(SessionCookies.NAME, "expired"));
        request.addHeader("X-Attendra-Client", "web");
        assertThat(SessionCookies.permits(request)).isTrue();
    }
    @Test void safeRequestsDoNotRequireCsrf() {
        var request = new MockHttpServletRequest("GET", "/api/employees/5/face");
        request.setCookies(new Cookie(SessionCookies.NAME, "session-a"));
        assertThat(SessionCookies.permits(request)).isTrue();
    }
}
