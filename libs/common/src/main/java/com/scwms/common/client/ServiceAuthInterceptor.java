package com.scwms.common.client;

import com.scwms.common.web.CorrelationIdFilter;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;

/**
 * Propagates X-Correlation-Id and relays the active user JWT (or fetches a Keycloak
 * client-credentials token for background jobs) on outbound service-to-service calls.
 */
@Component
public class ServiceAuthInterceptor implements ClientHttpRequestInterceptor {

    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final RestClient authClient;

    private volatile String cachedServiceToken;
    private volatile Instant tokenExpiresAt = Instant.EPOCH;

    public ServiceAuthInterceptor(
            @Value("${scwms.internal-client.token-uri:}") String tokenUri,
            @Value("${scwms.internal-client.client-id:}") String clientId,
            @Value("${scwms.internal-client.client-secret:}") String clientSecret
    ) {
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.authClient = RestClient.create();
    }

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution
    ) throws IOException {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null && !request.getHeaders().containsKey(CorrelationIdFilter.HEADER_NAME)) {
            request.getHeaders().add(CorrelationIdFilter.HEADER_NAME, correlationId);
        }

        if (!request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            String bearerToken = resolveBearerToken();
            if (bearerToken != null && !bearerToken.isBlank()) {
                request.getHeaders().setBearerAuth(bearerToken);
            }
        }

        return execution.execute(request, body);
    }

    private String resolveBearerToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return jwtAuth.getToken().getTokenValue();
        }
        return getOrFetchClientCredentialsToken();
    }

    @SuppressWarnings("unchecked")
    private synchronized String getOrFetchClientCredentialsToken() {
        if (tokenUri.isBlank() || clientId.isBlank() || clientSecret.isBlank()) {
            return null;
        }
        if (cachedServiceToken != null && Instant.now().isBefore(tokenExpiresAt.minusSeconds(30))) {
            return cachedServiceToken;
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        Map<String, Object> response = authClient.post()
                .uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);

        if (response != null && response.get("access_token") instanceof String token) {
            long expiresIn = response.get("expires_in") instanceof Number n ? n.longValue() : 300L;
            this.cachedServiceToken = token;
            this.tokenExpiresAt = Instant.now().plusSeconds(expiresIn);
            return token;
        }
        return null;
    }
}