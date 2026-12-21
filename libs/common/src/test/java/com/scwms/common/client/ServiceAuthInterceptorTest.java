package com.scwms.common.client;

import com.scwms.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ServiceAuthInterceptorTest {

    private final ClientHttpRequestExecution okExecution =
            (req, body) -> new MockClientHttpResponse(new byte[0], HttpStatus.OK);

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void intercept_withCorrelationIdAndUserJwt_propagatesBothHeaders() throws IOException {
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-abc");
        Jwt jwt = Jwt.withTokenValue("user-jwt-value")
                .header("alg", "none")
                .subject("user-1")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        ServiceAuthInterceptor interceptor = new ServiceAuthInterceptor("", "", "");
        MockClientHttpRequest request = new MockClientHttpRequest(
                HttpMethod.GET,
                URI.create("http://localhost:8082/api/v1/items")
        );

        ClientHttpResponse response = interceptor.intercept(request, new byte[0], okExecution);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("corr-abc", request.getHeaders().getFirst(CorrelationIdFilter.HEADER_NAME));
        assertEquals("Bearer user-jwt-value", request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void intercept_withExistingHeaders_doesNotOverwrite() throws IOException {
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-from-mdc");
        Jwt jwt = Jwt.withTokenValue("user-jwt-value")
                .header("alg", "none")
                .subject("user-1")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        ServiceAuthInterceptor interceptor = new ServiceAuthInterceptor("", "", "");
        MockClientHttpRequest request = new MockClientHttpRequest(
                HttpMethod.GET,
                URI.create("http://localhost:8082/api/v1/items")
        );
        request.getHeaders().add(CorrelationIdFilter.HEADER_NAME, "corr-preset");
        request.getHeaders().setBearerAuth("preset-token");

        interceptor.intercept(request, new byte[0], okExecution);

        assertEquals("corr-preset", request.getHeaders().getFirst(CorrelationIdFilter.HEADER_NAME));
        assertEquals("Bearer preset-token", request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void intercept_withoutUserJwtAndBlankClientConfig_omitsAuthorizationHeader() throws IOException {
        ServiceAuthInterceptor interceptor = new ServiceAuthInterceptor("", "", "");
        MockClientHttpRequest request = new MockClientHttpRequest(
                HttpMethod.GET,
                URI.create("http://localhost:8082/api/v1/items")
        );

        interceptor.intercept(request, new byte[0], okExecution);

        assertNull(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void intercept_withoutUserJwt_fetchesAndCachesClientCredentialsToken() throws IOException {
        ServiceAuthInterceptor interceptor = new ServiceAuthInterceptor(
                "http://auth.local/token",
                "scwms-internal",
                "test-placeholder"
        );
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo("http://auth.local/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andRespond(withSuccess(
                        "{\"access_token\":\"svc-token-123\",\"expires_in\":300}",
                        MediaType.APPLICATION_JSON
                ));
        ReflectionTestUtils.setField(interceptor, "authClient", builder.build());

        MockClientHttpRequest first = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://localhost:8082/a"));
        MockClientHttpRequest second = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://localhost:8082/b"));

        interceptor.intercept(first, new byte[0], okExecution);
        interceptor.intercept(second, new byte[0], okExecution);

        assertEquals("Bearer svc-token-123", first.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        assertEquals("Bearer svc-token-123", second.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        server.verify();
    }

    @Test
    void intercept_whenCachedTokenInsideRefreshWindow_refreshesToken() throws IOException {
        ServiceAuthInterceptor interceptor = new ServiceAuthInterceptor(
                "http://auth.local/token",
                "scwms-internal",
                "test-placeholder"
        );
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(times(2), requestTo("http://auth.local/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"access_token\":\"svc-token-refreshed\",\"expires_in\":300}",
                        MediaType.APPLICATION_JSON
                ));
        ReflectionTestUtils.setField(interceptor, "authClient", builder.build());

        MockClientHttpRequest first = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://localhost:8082/a"));
        interceptor.intercept(first, new byte[0], okExecution);

        ReflectionTestUtils.setField(interceptor, "tokenExpiresAt", Instant.now().plusSeconds(10));
        MockClientHttpRequest second = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://localhost:8082/b"));
        interceptor.intercept(second, new byte[0], okExecution);

        assertEquals("Bearer svc-token-refreshed", first.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        assertEquals("Bearer svc-token-refreshed", second.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        server.verify();
    }
}
