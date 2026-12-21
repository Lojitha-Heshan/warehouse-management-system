package com.scwms.fulfilment.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scwms.fulfilment.entity.CustomerOrder;
import com.scwms.fulfilment.entity.Shipment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NotificationServiceClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockRestServiceServer server;
    private NotificationServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new NotificationServiceClient(builder, "http://notify.local");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void sendOrderDispatchedNotification_withEmail_usesEmailChannelAndPropagatesHeaders() {
        Jwt jwt = Jwt.withTokenValue("tok-1").header("alg", "none").subject("u1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        MDC.put("correlationId", "corr-notif-1");
        CustomerOrder order = new CustomerOrder("ORD-77", "Alice", "  alice@acme.test  ", "Colombo", UUID.randomUUID(), null, "sys");
        Shipment shipment = new Shipment("SHP-77", order, "DHL", "TRK-77", "sys");

        server.expect(once(), requestTo("http://notify.local/api/notifications"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer tok-1"))
                .andExpect(header("X-Correlation-Id", "corr-notif-1"))
                .andExpect(req -> {
                    JsonNode node = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("EMAIL", node.get("channel").asText());
                    assertEquals("alice@acme.test", node.get("recipient").asText());
                    assertEquals("ORDER_DISPATCHED:" + shipment.getId(), node.get("idempotencyKey").asText());
                })
                .andRespond(withSuccess());

        assertTrue(client.sendOrderDispatchedNotification(shipment));
        server.verify();
    }

    @Test
    void sendOrderDispatchedNotification_withoutEmail_fallsBackToInAppAndOpsRecipient() {
        CustomerOrder order = new CustomerOrder("ORD-78", "Bob", "   ", "Kandy", UUID.randomUUID(), null, "sys");
        Shipment shipment = new Shipment("SHP-78", order, "UPS", "TRK-78", "sys");

        server.expect(once(), requestTo("http://notify.local/api/notifications"))
                .andExpect(req -> {
                    JsonNode node = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("IN_APP", node.get("channel").asText());
                    assertEquals("fulfilment-ops", node.get("recipient").asText());
                })
                .andRespond(withSuccess());

        assertTrue(client.sendOrderDispatchedNotification(shipment));
        server.verify();
    }

    @Test
    void sendOrderDispatchedNotification_whenRemoteFails_returnsFalse() {
        CustomerOrder order = new CustomerOrder("ORD-79", "Cara", "c@acme.test", "Galle", UUID.randomUUID(), null, "sys");
        Shipment shipment = new Shipment("SHP-79", order, "DHL", "TRK-79", "sys");

        server.expect(once(), requestTo("http://notify.local/api/notifications"))
                .andRespond(withServerError());

        assertFalse(client.sendOrderDispatchedNotification(shipment));
        server.verify();
    }
}
