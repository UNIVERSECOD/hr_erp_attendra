package com.hic.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

public final class SessionCookies {
    public static final String NAME = "attendra-session";
    private SessionCookies() {}

    public static String token(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (NAME.equals(cookie.getName())) return cookie.getValue();
            }
        }
        return null;
    }

    public static String csrf(String token) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean permits(HttpServletRequest request) {
        if (java.util.Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) return true;
        String path = request.getRequestURI();
        if (path.equals("/api/auth/session/login") || path.equals("/api/auth/session/initial-setup")) {
            return "web".equals(request.getHeader("X-Attendra-Client"));
        }
        String token = token(request);
        if (token == null) {
            return !request.getRequestURI().startsWith("/api/auth/session")
                    || "web".equals(request.getHeader("X-Attendra-Client"));
        }
        String supplied = request.getHeader("X-CSRF-Token");
        return supplied != null && MessageDigest.isEqual(
                csrf(token).getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
    }
}
