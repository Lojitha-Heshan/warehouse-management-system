package com.scwms.analytics.client;
import com.scwms.analytics.dto.LowStockItemAlertDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.scwms.analytics.config.AnalyticsCacheConfig;
import org.springframework.cache.annotation.Cacheable;

import java.math.BigDecimal;
import java.util.*;

@Component
public class SupplyChainAggregatorClient {

    private static final Logger log = LoggerFactory.getLogger(SupplyChainAggregatorClient.class);

    private final RestClient procurementClient;
    private final RestClient inventoryClient;
    private final RestClient fulfilmentClient;
    private final ObjectMapper objectMapper;

    public SupplyChainAggregatorClient(
            RestClient.Builder builder,
            @Value("${scwms.services.procurement-url}") String procurementUrl,
            @Value("${scwms.services.inventory-url}") String inventoryUrl,
            @Value("${scwms.services.fulfilment-url}") String fulfilmentUrl,
            ObjectMapper objectMapper
    ) {
        this.procurementClient = builder.baseUrl(procurementUrl).build();
        this.inventoryClient = builder.baseUrl(inventoryUrl).build();
        this.fulfilmentClient = builder.baseUrl(fulfilmentUrl).build();
        this.objectMapper = objectMapper;
    }

    @Cacheable(
            cacheNames = AnalyticsCacheConfig.METRICS_CACHE,
            key = "'live'",
            unless = "#result == null || !#result.degradedServices().isEmpty()"
    )
    public AggregatedMetrics collectCachedMetrics() {
        return collectLiveMetrics();
    }

    public AggregatedMetrics collectLiveMetrics() {
        List<String> degradedServices = new ArrayList<>();

        int totalWarehouses = 0;
        int activeSkus = 0;
        BigDecimal totalStockValue = BigDecimal.ZERO;
        List<LowStockItemAlertDto> lowStockItems = List.of();

        try {
            JsonNode whRoot = getJson(inventoryClient, "/api/warehouses?size=200");
            List<JsonNode> whList = extractList(whRoot);
            totalWarehouses = extractTotalCount(whRoot, whList);

            JsonNode itemRoot = getJson(inventoryClient, "/api/items?activeOnly=true&size=500");
            List<JsonNode> itemList = extractList(itemRoot);
            activeSkus = extractTotalCount(itemRoot, itemList);

            Map<String, BigDecimal> unitCostByItemId = new HashMap<>();
            for (JsonNode item : itemList) {
                String id = item.path("id").asText(null);
                if (id != null && item.hasNonNull("unitCost")) {
                    unitCostByItemId.put(id, item.get("unitCost").decimalValue());
                }
            }

            JsonNode balanceRoot = getJson(inventoryClient, "/api/inventory?size=500");
            for (JsonNode bal : extractList(balanceRoot)) {
                String itemId = bal.path("itemId").asText("");
                int onHand = bal.path("onHandQty").asInt(0);
                BigDecimal unitCost = unitCostByItemId.getOrDefault(itemId, BigDecimal.ZERO);
                totalStockValue = totalStockValue.add(unitCost.multiply(BigDecimal.valueOf(onHand)));
            }

            JsonNode lowStockRoot = getJson(inventoryClient, "/api/inventory/low-stock");
            List<LowStockItemAlertDto> parsedLowStock = new ArrayList<>();
            for (JsonNode node : extractList(lowStockRoot)) {
                parsedLowStock.add(new LowStockItemAlertDto(
                        node.path("warehouseId").asText(""),
                        node.path("warehouseCode").asText(""),
                        node.path("itemId").asText(""),
                        node.path("sku").asText(""),
                        node.path("itemName").asText(""),
                        node.path("availableQty").asInt(0),
                        node.path("reorderLevel").asInt(0)
                ));
            }
            lowStockItems = parsedLowStock;
        } catch (Exception ex) {
            log.warn("Failed to collect metrics from warehouse-inventory-service: {}", ex.getMessage());
            degradedServices.add("warehouse-inventory-service");
        }

        int openPurchaseOrders = 0;
        try {
            JsonNode poRoot = getJson(procurementClient, "/api/purchase-orders?size=200");
            for (JsonNode po : extractList(poRoot)) {
                String status = po.path("status").asText("");
                if (!"CANCELLED".equalsIgnoreCase(status) && !"RECEIVED".equalsIgnoreCase(status) && !"CLOSED".equalsIgnoreCase(status)) {
                    openPurchaseOrders++;
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to collect metrics from procurement-service: {}", ex.getMessage());
            degradedServices.add("procurement-service");
        }

        int pendingCustomerOrders = 0;
        int dispatchedOrders = 0;
        try {
            JsonNode orderRoot = getJson(fulfilmentClient, "/api/orders?size=200");
            for (JsonNode order : extractList(orderRoot)) {
                String status = order.path("status").asText("");
                if ("PENDING".equalsIgnoreCase(status) || "RESERVED".equalsIgnoreCase(status)) {
                    pendingCustomerOrders++;
                } else if ("DISPATCHED".equalsIgnoreCase(status)) {
                    dispatchedOrders++;
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to collect metrics from fulfilment-service: {}", ex.getMessage());
            degradedServices.add("fulfilment-service");
        }

        return new AggregatedMetrics(
                totalWarehouses,
                activeSkus,
                lowStockItems.size(),
                totalStockValue,
                openPurchaseOrders,
                pendingCustomerOrders,
                dispatchedOrders,
                lowStockItems,
                degradedServices
        );
    }

    private JsonNode getJson(RestClient client, String uri) {
        try {
            RestClient.RequestHeadersSpec<?> spec = client.get().uri(uri);

            String token = resolveBearerToken();
            if (token != null) {
                spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            }

            String correlationId = MDC.get("correlationId");
            if (correlationId != null && !correlationId.isBlank()) {
                spec.header("X-Correlation-Id", correlationId);
            }

            String body = spec.retrieve().body(String.class);
            if (body == null || body.isBlank()) {
                return objectMapper.createArrayNode();
            }
            return objectMapper.readTree(body);
        } catch (RestClientException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JSON response from " + uri, ex);
        }
    }

    private List<JsonNode> extractList(JsonNode root) {
        if (root == null || root.isNull()) {
            return List.of();
        }
        JsonNode arrayNode = root;
        if (root.isObject()) {
            if (root.has("items") && root.get("items").isArray()) {
                arrayNode = root.get("items");
            } else if (root.has("content") && root.get("content").isArray()) {
                arrayNode = root.get("content");
            }
        }
        if (!arrayNode.isArray()) {
            return List.of();
        }
        List<JsonNode> list = new ArrayList<>();
        arrayNode.forEach(list::add);
        return list;
    }

    private int extractTotalCount(JsonNode root, List<JsonNode> items) {
        if (root != null && root.isObject()) {
            if (root.hasNonNull("totalElements")) {
                return root.get("totalElements").asInt(items.size());
            }
            if (root.hasNonNull("totalItems")) {
                return root.get("totalItems").asInt(items.size());
            }
        }
        return items.size();
    }

    private String resolveBearerToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return jwtAuth.getToken().getTokenValue();
        }
        return null;
    }

    public record AggregatedMetrics(
            int totalWarehouses,
            int activeSkus,
            int lowStockCount,
            BigDecimal totalStockValue,
            int openPurchaseOrders,
            int pendingCustomerOrders,
            int dispatchedOrders,
            List<LowStockItemAlertDto> lowStockItems,
            List<String> degradedServices
    ) {
    }
}