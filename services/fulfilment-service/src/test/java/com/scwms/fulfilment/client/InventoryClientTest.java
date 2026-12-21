package com.scwms.fulfilment.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scwms.common.error.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class InventoryClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockRestServiceServer server;
    private InventoryClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new InventoryClient(builder, "http://inventory.local", objectMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void reserveReleaseAndDispatch_sendExpectedMovementTypesAndHeaders() {
        Jwt jwt = Jwt.withTokenValue("user-jwt").header("alg", "none").subject("u1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        MDC.put("correlationId", "corr-inv-1");
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer user-jwt"))
                .andExpect(header("X-Correlation-Id", "corr-inv-1"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(req -> {
                    JsonNode node = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("RESERVE", node.get("movementType").asText());
                    assertEquals(3, node.get("quantity").asInt());
                })
                .andRespond(withSuccess());

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andExpect(req -> {
                    JsonNode node = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("RELEASE_RESERVATION", node.get("movementType").asText());
                })
                .andRespond(withSuccess());

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andExpect(req -> {
                    JsonNode node = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("OUTBOUND_DISPATCH", node.get("movementType").asText());
                    assertTrue(node.get("fromReserved").asBoolean());
                })
                .andRespond(withSuccess());

        client.reserveStock("ORD-1", whId, itemId, 3, "hold");
        client.releaseReservation("ORD-1", whId, itemId, 3, "cancel");
        client.dispatchReservedStock("SHP-1", whId, itemId, 3, "ship");
        server.verify();
    }

    @Test
    void postStockMovement_4xxExtractsJsonMessage_5xxMapsToBadGateway_ioMapsToServiceUnavailable() {
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"Insufficient stock\"}"));

        ApiException badReq = assertThrows(ApiException.class,
                () -> client.reserveStock("ORD-1", whId, itemId, 99, "hold"));
        assertEquals(HttpStatus.BAD_REQUEST, badReq.getStatus());
        assertEquals("INVENTORY_SYNC_FAILED", badReq.getCode());
        assertTrue(badReq.getMessage().contains("Insufficient stock"));
        server.verify();
        server.reset();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andRespond(withServerError().body("not-json"));

        ApiException badGw = assertThrows(ApiException.class,
                () -> client.dispatchReservedStock("SHP-1", whId, itemId, 1, "ship"));
        assertEquals(HttpStatus.BAD_GATEWAY, badGw.getStatus());
        assertEquals("INVENTORY_SYNC_FAILED", badGw.getCode());
        server.verify();
        server.reset();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andRespond(withException(new IOException("connection refused")));

        ApiException unavailable = assertThrows(ApiException.class,
                () -> client.releaseReservation("ORD-1", whId, itemId, 1, "cancel"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getStatus());
        assertEquals("INVENTORY_SERVICE_UNAVAILABLE", unavailable.getCode());

        server.verify();
    }
}
