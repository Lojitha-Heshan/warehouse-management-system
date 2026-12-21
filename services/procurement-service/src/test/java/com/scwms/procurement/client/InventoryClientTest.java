package com.scwms.procurement.client;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

    private void authenticate(String token, String correlationId) {
        Jwt jwt = Jwt.withTokenValue(token).header("alg", "none").subject("u1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        MDC.put("correlationId", correlationId);
    }

    @Test
    void resolveItemIdBySku_paginatesMatchesCaseInsensitivelyAndPropagatesHeaders() {
        authenticate("proc-jwt", "corr-proc-1");
        UUID otherId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        server.expect(once(), requestTo("http://inventory.local/api/items?page=0&size=100"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer proc-jwt"))
                .andExpect(header("X-Correlation-Id", "corr-proc-1"))
                .andRespond(withSuccess(
                        "{\"items\":[{\"sku\":\"SKU-OTHER\",\"id\":\"" + otherId + "\"}],\"last\":false}",
                        MediaType.APPLICATION_JSON
                ));

        server.expect(once(), requestTo("http://inventory.local/api/items?page=1&size=100"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer proc-jwt"))
                .andExpect(header("X-Correlation-Id", "corr-proc-1"))
                .andRespond(withSuccess(
                        "{\"items\":[{\"sku\":\"sku-bolt\",\"id\":\"" + targetId + "\"}],\"last\":true}",
                        MediaType.APPLICATION_JSON
                ));

        UUID resolved = client.resolveItemIdBySku("  sku-bolt  ");
        assertEquals(targetId, resolved);
        server.verify();
    }

    @Test
    void resolveItemIdBySku_notFoundOrEmptyItems_throwsBadRequest() {
        server.expect(once(), requestTo("http://inventory.local/api/items?page=0&size=100"))
                .andRespond(withSuccess("{\"items\":[{\"sku\":\"SKU-NO-ID\",\"id\":null}],\"last\":false}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://inventory.local/api/items?page=1&size=100"))
                .andRespond(withSuccess("{\"items\":[],\"last\":false}", MediaType.APPLICATION_JSON));

        ApiException ex = assertThrows(ApiException.class, () -> client.resolveItemIdBySku("SKU-NO-ID"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("ITEM_SKU_NOT_FOUND", ex.getCode());
        server.verify();
    }

    @Test
    void resolveItemIdBySku_blankOrInvalidJson_throwsBadGateway() {
        server.expect(once(), requestTo("http://inventory.local/api/items?page=0&size=100"))
                .andRespond(withSuccess("   ", MediaType.TEXT_PLAIN));
        ApiException blankEx = assertThrows(ApiException.class, () -> client.resolveItemIdBySku("SKU-1"));
        assertEquals(HttpStatus.BAD_GATEWAY, blankEx.getStatus());
        assertEquals("INVENTORY_INVALID_RESPONSE", blankEx.getCode());
        server.verify();
        server.reset();

        server.expect(once(), requestTo("http://inventory.local/api/items?page=0&size=100"))
                .andRespond(withSuccess("{not-json", MediaType.APPLICATION_JSON));
        ApiException jsonEx = assertThrows(ApiException.class, () -> client.resolveItemIdBySku("SKU-1"));
        assertEquals(HttpStatus.BAD_GATEWAY, jsonEx.getStatus());
        assertEquals("INVENTORY_INVALID_RESPONSE", jsonEx.getCode());
        server.verify();
    }

    @Test
    void recordInboundReceiptAndReversal_sendExpectedMovementTypesAndHeaders() {
        authenticate("proc-jwt-2", "corr-proc-2");
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer proc-jwt-2"))
                .andExpect(header("X-Correlation-Id", "corr-proc-2"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(req -> {
                    JsonNode body = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("GRN-1", body.get("referenceNumber").asText());
                    assertEquals("INBOUND_RECEIPT", body.get("movementType").asText());
                    assertEquals(12, body.get("quantity").asInt());
                    assertTrue(body.get("fromReserved").isNull());
                })
                .andRespond(withSuccess());

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(req -> {
                    JsonNode body = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("GRN-1-REV", body.get("referenceNumber").asText());
                    assertEquals("ADJUSTMENT_OUT", body.get("movementType").asText());
                    assertEquals(12, body.get("quantity").asInt());
                })
                .andRespond(withSuccess());

        client.recordInboundReceipt("GRN-1", whId, itemId, 12, "GRN receipt");
        client.recordInboundReversal("GRN-1-REV", whId, itemId, 12, "Auto-reversal");
        server.verify();
    }

    @Test
    void postStockMovement_maps4xx5xxAndIoErrors() {
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"Warehouse inactive\"}"));
        ApiException badReq = assertThrows(ApiException.class,
                () -> client.recordInboundReceipt("GRN-2", whId, itemId, 5, "receipt"));
        assertEquals(HttpStatus.BAD_REQUEST, badReq.getStatus());
        assertEquals("INVENTORY_SYNC_FAILED", badReq.getCode());
        assertTrue(badReq.getMessage().contains("Warehouse inactive"));
        server.verify();
        server.reset();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andRespond(withServerError().body("not-json"));
        ApiException badGw = assertThrows(ApiException.class,
                () -> client.recordInboundReversal("GRN-2-REV", whId, itemId, 5, "reversal"));
        assertEquals(HttpStatus.BAD_GATEWAY, badGw.getStatus());
        assertEquals("INVENTORY_SYNC_FAILED", badGw.getCode());
        server.verify();
        server.reset();

        server.expect(once(), requestTo("http://inventory.local/api/stock-movements"))
                .andRespond(withException(new IOException("connection refused")));
        ApiException unavailable = assertThrows(ApiException.class,
                () -> client.recordInboundReceipt("GRN-3", whId, itemId, 1, "receipt"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getStatus());
        assertEquals("INVENTORY_SERVICE_UNAVAILABLE", unavailable.getCode());
        server.verify();
    }
}
