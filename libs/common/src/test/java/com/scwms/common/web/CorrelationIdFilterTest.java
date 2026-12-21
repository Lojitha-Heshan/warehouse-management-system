package com.scwms.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void doFilter_withValidHeader_propagatesHeaderAndClearsMdc() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "req-123.abc_XYZ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInside = new AtomicReference<>();

        FilterChain chain = (req, res) -> mdcInside.set(MDC.get(CorrelationIdFilter.MDC_KEY));
        filter.doFilter(request, response, chain);

        assertEquals("req-123.abc_XYZ", mdcInside.get());
        assertEquals("req-123.abc_XYZ", response.getHeader(CorrelationIdFilter.HEADER_NAME));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void doFilter_withoutHeader_generatesUuidAndClearsMdc() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInside = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> mdcInside.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        String respId = response.getHeader(CorrelationIdFilter.HEADER_NAME);
        assertEquals(mdcInside.get(), respId);
        assertDoesNotThrow(() -> UUID.fromString(respId));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void doFilter_withUnsafeOrOverlongHeader_replacesWithUuid() throws ServletException, IOException {
        for (String bad : new String[]{"bad id!\r\nX-Injected: 1", "a".repeat(65)}) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
            request.addHeader(CorrelationIdFilter.HEADER_NAME, bad);
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, (req, res) -> {
            });

            String respId = response.getHeader(CorrelationIdFilter.HEADER_NAME);
            assertNotEquals(bad, respId);
            assertDoesNotThrow(() -> UUID.fromString(respId));
            assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
        }
    }

    @Test
    void doFilter_whenChainThrows_stillClearsMdc() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/boom");
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "trace-err-1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain failingChain = (req, res) -> {
            assertEquals("trace-err-1", MDC.get(CorrelationIdFilter.MDC_KEY));
            throw new RuntimeException("boom");
        };

        assertThrows(RuntimeException.class, () -> filter.doFilter(request, response, failingChain));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}
