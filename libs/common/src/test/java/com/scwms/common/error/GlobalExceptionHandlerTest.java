package com.scwms.common.error;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void handleApiException_mapsDomainStatusCodePathAndCorrelationId() {
        MDC.put("correlationId", "corr-123");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/items");

        ResponseEntity<ApiError> response = handler.handleApiException(
                ApiException.conflict("DUPLICATE_SKU", "SKU already exists"),
                request
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        ApiError body = response.getBody();
        assertNotNull(body);
        assertNotNull(body.timestamp());
        assertEquals(409, body.status());
        assertEquals("Conflict", body.error());
        assertEquals("DUPLICATE_SKU", body.code());
        assertEquals("SKU already exists", body.message());
        assertEquals("/api/v1/items", body.path());
        assertEquals("corr-123", body.correlationId());
        assertNull(body.fieldErrors());
    }

    @Test
    void handleValidation_duplicateField_keepsFirstMessageAndReturnsBadRequest() throws NoSuchMethodException {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "req");
        bindingResult.addError(new FieldError("req", "sku", "must not be blank"));
        bindingResult.addError(new FieldError("req", "sku", "second error ignored"));
        bindingResult.addError(new FieldError("req", "quantity", "must be positive"));

        Method target = GlobalExceptionHandlerTest.class.getDeclaredMethod("validationTarget", String.class);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(
                new MethodParameter(target, 0),
                bindingResult
        );

        ResponseEntity<ApiError> response = handler.handleValidation(
                ex,
                new MockHttpServletRequest("POST", "/api/v1/items")
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ApiError body = response.getBody();
        assertNotNull(body);
        assertEquals("VALIDATION_FAILED", body.code());
        assertEquals("Request validation failed", body.message());
        assertEquals(Map.of("sku", "must not be blank", "quantity", "must be positive"), body.fieldErrors());
    }

    @Test
    void handleAccessDenied_returnsForbiddenWithSafeMessage() {
        ResponseEntity<ApiError> response = handler.handleAccessDenied(
                new AccessDeniedException("sensitive detail"),
                new MockHttpServletRequest("DELETE", "/api/v1/items/1")
        );

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        ApiError body = response.getBody();
        assertNotNull(body);
        assertEquals("ACCESS_DENIED", body.code());
        assertEquals("You do not have permission to perform this operation", body.message());
        assertNull(body.fieldErrors());
    }

    @Test
    void handleIllegalState_mapsIllegalArgumentAndStateToBadRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/v1/orders/1");

        ResponseEntity<ApiError> argResp = handler.handleIllegalState(new IllegalArgumentException("bad arg"), request);
        assertEquals(HttpStatus.BAD_REQUEST, argResp.getStatusCode());
        assertNotNull(argResp.getBody());
        assertEquals("INVALID_OPERATION", argResp.getBody().code());
        assertEquals("bad arg", argResp.getBody().message());

        ResponseEntity<ApiError> stateResp = handler.handleIllegalState(new IllegalStateException("bad state"), request);
        assertEquals(HttpStatus.BAD_REQUEST, stateResp.getStatusCode());
        assertNotNull(stateResp.getBody());
        assertEquals("INVALID_OPERATION", stateResp.getBody().code());
        assertEquals("bad state", stateResp.getBody().message());
    }

    @Test
    void handleUnexpected_returnsGenericInternalErrorWithoutLeakingExceptionMessage() {
        MDC.put("correlationId", "corr-999");

        ResponseEntity<ApiError> response = handler.handleUnexpected(
                new RuntimeException("internal database failure details"),
                new MockHttpServletRequest("GET", "/api/v1/overview")
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        ApiError body = response.getBody();
        assertNotNull(body);
        assertEquals("INTERNAL_ERROR", body.code());
        assertEquals("An unexpected error occurred. Please contact support with the correlation ID.", body.message());
        assertEquals("corr-999", body.correlationId());
        assertNull(body.fieldErrors());
    }

    @SuppressWarnings("unused")
    private void validationTarget(String input) {
    }
}
