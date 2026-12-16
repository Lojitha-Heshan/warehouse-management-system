package com.scwms.fulfilment.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scwms.common.error.ApiException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.UUID;

@Component
public class InventoryClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public InventoryClient(
            RestClient.Builder restClientBuilder,
            @Value("${scwms.services.inventory-url}") String inventoryServiceUrl,
            ObjectMapper objectMapper
    ) {
        this.restClient = restClientBuilder
                .baseUrl(inventoryServiceUrl)
                .build();
        this.objectMapper = objectMapper;
    }

    public void reserveStock(String referenceNumber, UUID warehouseId, UUID itemId, int quantity, String reason) {
        postStockMovement(new StockMovementCommand(
                referenceNumber, warehouseId, itemId, "RESERVE", quantity, null, reason
        ));
    }

    public void releaseReservation(String referenceNumber, UUID warehouseId, UUID itemId, int quantity, String reason) {
        postStockMovement(new StockMovementCommand(
                referenceNumber, warehouseId, itemId, "RELEASE_RESERVATION", quantity, null, reason
        ));
    }

    public void dispatchReservedStock(String referenceNumber, UUID warehouseId, UUID itemId, int quantity, String reason) {
        postStockMovement(new StockMovementCommand(
                referenceNumber, warehouseId, itemId, "OUTBOUND_DISPATCH", quantity, true, reason
        ));
    }

    private void postStockMovement(StockMovementCommand command) {
        try {
            RestClient.RequestBodySpec requestSpec = restClient.post()
                    .uri("/api/stock-movements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(command);

            String bearerToken = resolveCurrentBearerToken();
            if (bearerToken != null) {
                requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
            }

            String correlationId = MDC.get("correlationId");
            if (correlationId != null && !correlationId.isBlank()) {
                requestSpec.header("X-Correlation-Id", correlationId);
            }

            requestSpec.retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            String message = extractRemoteErrorMessage(ex);
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            if (status == null || status.is5xxServerError()) {
                status = HttpStatus.BAD_GATEWAY;
            }
            throw new ApiException(status, "INVENTORY_SYNC_FAILED",
                    "Inventory service rejected " + command.movementType() + " for SKU item " + command.itemId() + ": " + message);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Unable to reach warehouse-inventory-service: " + ex.getMessage());
        }
    }

    private String resolveCurrentBearerToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return jwtAuth.getToken().getTokenValue();
        }
        return null;
    }

    private String extractRemoteErrorMessage(RestClientResponseException ex) {
        try {
            String body = ex.getResponseBodyAsString();
            if (body != null && !body.isBlank()) {
                JsonNode root = objectMapper.readTree(body);
                if (root.hasNonNull("message")) {
                    return root.get("message").asText();
                }
            }
        } catch (Exception ignored) {
        }
        return ex.getStatusText();
    }

    private record StockMovementCommand(
            String referenceNumber,
            UUID warehouseId,
            UUID itemId,
            String movementType,
            int quantity,
            Boolean fromReserved,
            String reason
    ) {
    }
}