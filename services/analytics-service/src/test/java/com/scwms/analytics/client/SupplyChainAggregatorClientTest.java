package com.scwms.analytics.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scwms.analytics.client.SupplyChainAggregatorClient.AggregatedMetrics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SupplyChainAggregatorClientTest {

    private MockRestServiceServer server;
    private SupplyChainAggregatorClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new SupplyChainAggregatorClient(
                builder,
                "http://procurement.local",
                "http://inventory.local",
                "http://fulfilment.local",
                new ObjectMapper()
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void collectLiveMetrics_allServicesHealthy_aggregatesCountsValueAndPropagatesHeaders() {
        Jwt jwt = Jwt.withTokenValue("agg-jwt").header("alg", "none").subject("u1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        MDC.put("correlationId", "corr-agg-1");

        server.expect(once(), requestTo("http://inventory.local/api/warehouses?size=200"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer agg-jwt"))
                .andExpect(header("X-Correlation-Id", "corr-agg-1"))
                .andRespond(withSuccess("{\"content\":[{\"id\":\"w1\"}],\"totalItems\":5}", MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("http://inventory.local/api/items?activeOnly=true&size=500"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer agg-jwt"))
                .andRespond(withSuccess(
                        "{\"items\":[{\"id\":\"i1\",\"unitCost\":12.50},{\"id\":\"i2\",\"unitCost\":3.00},{\"id\":\"i3\",\"unitCost\":null}],\"totalElements\":42}",
                        MediaType.APPLICATION_JSON
                ));

        server.expect(once(), requestTo("http://inventory.local/api/inventory?size=500"))
                .andRespond(withSuccess(
                        "{\"items\":[{\"itemId\":\"i1\",\"onHandQty\":4},{\"itemId\":\"i2\",\"onHandQty\":10},{\"itemId\":\"i3\",\"onHandQty\":7},{\"itemId\":\"missing\",\"onHandQty\":9}]}",
                        MediaType.APPLICATION_JSON
                ));

        server.expect(once(), requestTo("http://inventory.local/api/inventory/low-stock"))
                .andRespond(withSuccess(
                        "[{\"warehouseId\":\"w1\",\"warehouseCode\":\"WH-1\",\"itemId\":\"i1\",\"sku\":\"SKU-1\",\"itemName\":\"Bolt\",\"availableQty\":2,\"reorderLevel\":10}]",
                        MediaType.APPLICATION_JSON
                ));

        server.expect(once(), requestTo("http://procurement.local/api/purchase-orders?size=200"))
                .andExpect(header("X-Correlation-Id", "corr-agg-1"))
                .andRespond(withSuccess(
                        "{\"items\":[{\"status\":\"APPROVED\"},{\"status\":\"CANCELLED\"},{\"status\":\"received\"},{\"status\":\"CLOSED\"},{\"status\":\"DRAFT\"}]}",
                        MediaType.APPLICATION_JSON
                ));

        server.expect(once(), requestTo("http://fulfilment.local/api/orders?size=200"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer agg-jwt"))
                .andRespond(withSuccess(
                        "{\"content\":[{\"status\":\"PENDING\"},{\"status\":\"RESERVED\"},{\"status\":\"DISPATCHED\"},{\"status\":\"delivered\"},{\"status\":\"CANCELLED\"}]}",
                        MediaType.APPLICATION_JSON
                ));

        AggregatedMetrics metrics = client.collectCachedMetrics();

        assertEquals(5, metrics.totalWarehouses());
        assertEquals(42, metrics.activeSkus());
        assertEquals(1, metrics.lowStockCount());
        assertEquals(0, new BigDecimal("80.00").compareTo(metrics.totalStockValue()));
        assertEquals(2, metrics.openPurchaseOrders());
        assertEquals(2, metrics.pendingCustomerOrders());
        assertEquals(1, metrics.dispatchedOrders());
        assertEquals("SKU-1", metrics.lowStockItems().get(0).sku());
        assertTrue(metrics.degradedServices().isEmpty());
        server.verify();
    }

    @Test
    void collectLiveMetrics_partialFailures_marksOnlyFailedServicesDegraded() {
        server.expect(once(), requestTo("http://inventory.local/api/warehouses?size=200"))
                .andRespond(withSuccess("{not-json", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://procurement.local/api/purchase-orders?size=200"))
                .andRespond(withServerError());
        server.expect(once(), requestTo("http://fulfilment.local/api/orders?size=200"))
                .andRespond(withSuccess("{\"items\":[{\"status\":\"PENDING\"}]}", MediaType.APPLICATION_JSON));

        AggregatedMetrics metrics = client.collectLiveMetrics();

        assertEquals(List.of("warehouse-inventory-service", "procurement-service"), metrics.degradedServices());
        assertEquals(0, metrics.totalWarehouses());
        assertEquals(0, metrics.openPurchaseOrders());
        assertEquals(1, metrics.pendingCustomerOrders());
        assertEquals(0, BigDecimal.ZERO.compareTo(metrics.totalStockValue()));
        server.verify();
    }
}
