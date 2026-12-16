package com.scwms.inventory.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.inventory.dto.StockBalanceResponse;
import com.scwms.inventory.service.InventoryService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<StockBalanceResponse> getBalances(
            @RequestParam(required = false) UUID warehouseId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return inventoryService.getBalances(warehouseId, pageable);
    }

    @GetMapping("/warehouses/{warehouseId}/items/{itemId}")
    @PreAuthorize("isAuthenticated()")
    public StockBalanceResponse getBalance(@PathVariable UUID warehouseId, @PathVariable UUID itemId) {
        return inventoryService.getBalance(warehouseId, itemId);
    }

    @GetMapping("/low-stock")
    @PreAuthorize("isAuthenticated()")
    public List<StockBalanceResponse> getLowStockAlerts() {
        return inventoryService.getLowStockAlerts();
    }
}