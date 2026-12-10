package com.dysky.spyrosoft_backend.client;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIdFilterTest {

    private final ClientIdFilter filter = new ClientIdFilter(true);

    @Test
    void issuesNewHttpOnlyCookieWhenThereIsNone() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/reservations");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        UUID clientId = (UUID) request.getAttribute(ClientIdFilter.REQUEST_ATTRIBUTE);
        assertThat(clientId).isNotNull();
        assertThat(setCookie)
                .startsWith("client_id=" + clientId)
                .contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/api");
    }

    @Test
    void reusesExistingCookieWithoutSettingNewOne() throws Exception {
        UUID existing = UUID.randomUUID();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/reservations");
        request.setCookies(new Cookie(ClientIdFilter.COOKIE_NAME, existing.toString()));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(request.getAttribute(ClientIdFilter.REQUEST_ATTRIBUTE)).isEqualTo(existing);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    void replacesCookieThatIsNotUuid() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/reservations");
        request.setCookies(new Cookie(ClientIdFilter.COOKIE_NAME, "not-a-uuid"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(request.getAttribute(ClientIdFilter.REQUEST_ATTRIBUTE)).isInstanceOf(UUID.class);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNotNull();
    }

    @Test
    void skipsRequestsOutsideApi() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(request.getAttribute(ClientIdFilter.REQUEST_ATTRIBUTE)).isNull();
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    void secureFlagCanBeTurnedOff() throws Exception {
        ClientIdFilter insecureFilter = new ClientIdFilter(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/reservations");
        MockHttpServletResponse response = new MockHttpServletResponse();

        insecureFilter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).doesNotContain("Secure");
    }
}
