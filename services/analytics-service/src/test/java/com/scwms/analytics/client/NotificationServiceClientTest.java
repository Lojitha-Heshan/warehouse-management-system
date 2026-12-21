package com.scwms.analytics.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scwms.analytics.domain.AlertSeverity;
import com.scwms.analytics.entity.OperationalAlert;
import com.scwms.common.notify.NotificationEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NotificationServiceClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private KafkaTemplate<String, NotificationEvent> kafkaTemplate;
    private MockRestServiceServer server;
    private NotificationServiceClient client;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        kafkaTemplate = mock(KafkaTemplate.class);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new NotificationServiceClient(builder, "http://notify.local", kafkaTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private OperationalAlert sampleAlert() {
        return new OperationalAlert(
                "LOW_STOCK", AlertSeverity.CRITICAL, "warehouse-inventory-service",
                "LOW_STOCK:WH-1:SKU-1", "Low stock", "SKU-1 is out of stock"
        );
    }

    @Test
    void sendLowStockAlertNotification_publishesToKafkaAndSkipsRest() {
        MDC.put("correlationId", "corr-kafka-1");
        OperationalAlert alert = sampleAlert();
        when(kafkaTemplate.send(anyString(), anyString(), any(NotificationEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        assertTrue(client.sendLowStockAlertNotification(alert));

        ArgumentCaptor<NotificationEvent> captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(kafkaTemplate).send(eq(NotificationEvent.TOPIC), eq(alert.getReferenceKey()), captor.capture());
        NotificationEvent event = captor.getValue();
        assertEquals("IN_APP", event.channel());
        assertEquals("LOW_STOCK_ALERT", event.eventType());
        assertEquals("CRITICAL", event.severity());
        assertEquals("warehouse-managers", event.recipient());
        assertEquals("analytics-service", event.sourceService());
        assertEquals("ANALYTICS_ALERT:" + alert.getId(), event.idempotencyKey());
        assertEquals("corr-kafka-1", event.correlationId());
        assertNotNull(event.occurredAt());
        server.verify();
    }

    @Test
    void sendLowStockAlertNotification_whenKafkaFails_fallsBackToRestWithHeaders() {
        Jwt jwt = Jwt.withTokenValue("jwt-agg").header("alg", "none").subject("u1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        MDC.put("correlationId", "corr-fb-1");
        OperationalAlert alert = sampleAlert();
        when(kafkaTemplate.send(anyString(), anyString(), any(NotificationEvent.class)))
                .thenThrow(new RuntimeException("Kafka unavailable"));

        server.expect(once(), requestTo("http://notify.local/api/notifications"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer jwt-agg"))
                .andExpect(header("X-Correlation-Id", "corr-fb-1"))
                .andExpect(req -> {
                    JsonNode node = objectMapper.readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertEquals("LOW_STOCK_ALERT", node.get("eventType").asText());
                    assertEquals("ANALYTICS_ALERT:" + alert.getId(), node.get("idempotencyKey").asText());
                })
                .andRespond(withSuccess());

        assertTrue(client.sendLowStockAlertNotification(alert));
        server.verify();
    }

    @Test
    void sendLowStockAlertNotification_whenKafkaAndRestBothFail_returnsFalse() {
        OperationalAlert alert = sampleAlert();
        when(kafkaTemplate.send(anyString(), anyString(), any(NotificationEvent.class)))
                .thenThrow(new RuntimeException("Kafka down"));
        server.expect(once(), requestTo("http://notify.local/api/notifications"))
                .andRespond(withServerError());

        assertFalse(client.sendLowStockAlertNotification(alert));
        server.verify();
    }
}
