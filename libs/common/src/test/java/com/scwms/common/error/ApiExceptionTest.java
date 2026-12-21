package com.scwms.common.error;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiExceptionTest {

    @Test
    void factoryMethods_assignExpectedStatusCodeAndMessage() {
        ApiException badRequest = ApiException.badRequest("BAD_INPUT", "Invalid quantity");
        assertEquals(HttpStatus.BAD_REQUEST, badRequest.getStatus());
        assertEquals("BAD_INPUT", badRequest.getCode());
        assertEquals("Invalid quantity", badRequest.getMessage());

        ApiException notFound = ApiException.notFound("NOT_FOUND", "Item missing");
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
        assertEquals("NOT_FOUND", notFound.getCode());
        assertEquals("Item missing", notFound.getMessage());

        ApiException conflict = ApiException.conflict("DUPLICATE_SKU", "SKU exists");
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
        assertEquals("DUPLICATE_SKU", conflict.getCode());
        assertEquals("SKU exists", conflict.getMessage());

        ApiException forbidden = ApiException.forbidden("DENIED", "Action forbidden");
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatus());
        assertEquals("DENIED", forbidden.getCode());
        assertEquals("Action forbidden", forbidden.getMessage());
    }
}
