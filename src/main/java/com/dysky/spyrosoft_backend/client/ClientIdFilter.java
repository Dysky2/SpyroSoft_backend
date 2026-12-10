package com.dysky.spyrosoft_backend.client;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

/**
 * Gives every browser an anonymous id in a cookie, so "my reservations" work without login.
 * <ul>
 *   <li>HttpOnly: JavaScript cannot read the id, so it cannot leak through XSS.</li>
 *   <li>SameSite=Lax: other sites cannot send it with POST/DELETE requests (CSRF).</li>
 *   <li>Secure: sent only over HTTPS; configurable, because local development may use plain HTTP.</li>
 * </ul>
 * The id is also put into a request attribute, so even the very first request already has one.
 */
@Component
public class ClientIdFilter extends OncePerRequestFilter {

    public static final String COOKIE_NAME = "client_id";
    public static final String REQUEST_ATTRIBUTE = "clientId";
    private static final Duration COOKIE_MAX_AGE = Duration.ofDays(365);

    private final boolean secureCookie;

    public ClientIdFilter(@Value("${app.client-cookie.secure}") boolean secureCookie) {
        this.secureCookie = secureCookie;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        UUID clientId = readClientId(request);
        if (clientId == null) {
            clientId = UUID.randomUUID();
            ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, clientId.toString())
                    .httpOnly(true)
                    .secure(secureCookie)
                    .sameSite("Lax")
                    .path("/api")
                    .maxAge(COOKIE_MAX_AGE)
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        request.setAttribute(REQUEST_ATTRIBUTE, clientId);
        chain.doFilter(request, response);
    }

    private UUID readClientId(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, COOKIE_NAME);
        if (cookie == null) {
            return null;
        }
        try {
            return UUID.fromString(cookie.getValue());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
