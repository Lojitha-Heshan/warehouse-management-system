package com.scwms.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CorrelationIdGatewayFilterTest {

    private final CorrelationIdGatewayFilter filter = new CorrelationIdGatewayFilter();

    @Test
    void filter_withValidHeader_propagatesToDownstreamAndResponse() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/items")
                        .header(CorrelationIdGatewayFilter.HEADER_NAME, "gw-trace_01.ok")
                        .build()
        );
        AtomicReference<String> forwarded = new AtomicReference<>();
        WebFilterChain chain = ex -> {
            forwarded.set(ex.getRequest().getHeaders().getFirst(CorrelationIdGatewayFilter.HEADER_NAME));
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertEquals("gw-trace_01.ok", forwarded.get());
        assertEquals("gw-trace_01.ok", exchange.getResponse().getHeaders().getFirst(CorrelationIdGatewayFilter.HEADER_NAME));
    }

    @Test
    void filter_withoutHeader_generatesMatchingUuidForRequestAndResponse() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/actuator/health").build()
        );
        AtomicReference<String> forwarded = new AtomicReference<>();
        WebFilterChain chain = ex -> {
            forwarded.set(ex.getRequest().getHeaders().getFirst(CorrelationIdGatewayFilter.HEADER_NAME));
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        String respId = exchange.getResponse().getHeaders().getFirst(CorrelationIdGatewayFilter.HEADER_NAME);
        assertNotNull(respId);
        assertEquals(forwarded.get(), respId);
        assertDoesNotThrow(() -> UUID.fromString(respId));
    }

    @Test
    void filter_withUnsafeOrOverlongHeader_replacesWithUuid() {
        for (String bad : new String[]{"bad header with spaces", "x".repeat(65)}) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/items")
                            .header(CorrelationIdGatewayFilter.HEADER_NAME, bad)
                            .build()
            );
            AtomicReference<String> forwarded = new AtomicReference<>();
            WebFilterChain chain = ex -> {
                forwarded.set(ex.getRequest().getHeaders().getFirst(CorrelationIdGatewayFilter.HEADER_NAME));
                return Mono.empty();
            };

            filter.filter(exchange, chain).block();

            String respId = exchange.getResponse().getHeaders().getFirst(CorrelationIdGatewayFilter.HEADER_NAME);
            assertNotEquals(bad, respId);
            assertEquals(forwarded.get(), respId);
            assertDoesNotThrow(() -> UUID.fromString(respId));
        }
    }
}
