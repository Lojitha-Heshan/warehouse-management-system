package com.scwms.procurement.client;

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

import java.io.IOException;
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

    public UUID resolveItemIdBySku(String sku) {
        String targetSku = sku.trim().toUpperCase();
        int page = 0;

        while (page < 50) {
            int currentPage = page;
            try {
                RestClient.RequestHeadersSpec<?> requestSpec = restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/api/items")
                                .queryParam("page", currentPage)
                                .queryParam("size", 100)
                                .build());

                applyContextHeaders(requestSpec);

                String body = requestSpec.retrieve().body(String.class);
                if (body == null || body.isBlank()) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_INVALID_RESPONSE",
                            "Empty response received from warehouse-inventory-service while resolving SKU: " + targetSku);
                }

                JsonNode root = objectMapper.readTree(body);
                JsonNode items = root.path("items");
                if (items.isArray()) {
                    for (JsonNode item : items) {
                        String itemSku = item.hasNonNull("sku") ? item.get("sku").asText() : "";
                        if (targetSku.equalsIgnoreCase(itemSku) && item.hasNonNull("id")) {
                            return UUID.fromString(item.get("id").asText());
                        }
                    }
                }

                boolean isLast = root.path("last").asBoolean(true);
                if (items.isEmpty() || isLast) {
                    break;
                }
                page++;
            } catch (RestClientResponseException ex) {
                throw mapRemoteException(ex, "lookup SKU " + targetSku);
            } catch (RestClientException ex) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                        "Unable to reach warehouse-inventory-service: " + ex.getMessage());
            } catch (IOException ex) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_INVALID_RESPONSE",
                        "Failed to parse catalog items response for SKU " + targetSku + ": " + ex.getMessage());
            }
        }

        throw new ApiException(HttpStatus.BAD_REQUEST, "ITEM_SKU_NOT_FOUND",
                "Catalog item not found in warehouse-inventory-service for SKU: " + targetSku);
    }

    public void recordInboundReceipt(
            String referenceNumber,
            UUID warehouseId,
            UUID itemId,
            int quantity,
            String reason
    ) {
        postStockMovement(referenceNumber, warehouseId, itemId, "INBOUND_RECEIPT", quantity, reason);
    }

    public void recordInboundReversal(
            String referenceNumber,
            UUID warehouseId,
            UUID itemId,
            int quantity,
            String reason
    ) {
        postStockMovement(referenceNumber, warehouseId, itemId, "ADJUSTMENT_OUT", quantity, reason);
    }

    private void postStockMovement(
            String referenceNumber,
            UUID warehouseId,
            UUID itemId,
            String movementType,
            int quantity,
            String reason
    ) {
        StockMovementCommand command = new StockMovementCommand(
                referenceNumber,
                warehouseId,
                itemId,
                movementType,
                quantity,
                null,
                reason
        );

        try {
            RestClient.RequestBodySpec requestSpec = restClient.post()
                    .uri("/api/stock-movements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(command);

            applyContextHeaders(requestSpec);
            requestSpec.retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapRemoteException(ex, movementType + " for item " + itemId);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE",
                    "Unable to reach warehouse-inventory-service: " + ex.getMessage());
        }
    }

    private void applyContextHeaders(RestClient.RequestHeadersSpec<?> requestSpec) {
        String bearerToken = resolveCurrentBearerToken();
        if (bearerToken != null) {
            requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
        }

        String correlationId = MDC.get("correlationId");
        if (correlationId != null && !correlationId.isBlank()) {
            requestSpec.header("X-Correlation-Id", correlationId);
        }
    }

    private String resolveCurrentBearerToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return jwtAuth.getToken().getTokenValue();
        }
        return null;
    }

    private ApiException mapRemoteException(RestClientResponseException ex, String action) {
        String message = extractRemoteErrorMessage(ex);
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null || status.is5xxServerError()) {
            status = HttpStatus.BAD_GATEWAY;
        }
        return new ApiException(status, "INVENTORY_SYNC_FAILED",
                "Inventory service rejected " + action + ": " + message);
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