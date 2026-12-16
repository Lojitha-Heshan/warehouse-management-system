package com.scwms.inventory.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.inventory.dto.RecordStockMovementRequest;
import com.scwms.inventory.dto.StockMovementResponse;
import com.scwms.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/stock-movements")
public class StockMovementController {

    private final InventoryService inventoryService;

    public StockMovementController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'WAREHOUSE_OPERATOR', 'INVENTORY_CLERK')")
    public StockMovementResponse record(@Valid @RequestBody RecordStockMovementRequest request) {
        return inventoryService.recordMovement(request);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<StockMovementResponse> list(
            @RequestParam(required = false) UUID warehouseId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return inventoryService.getMovements(warehouseId, pageable);
    }
}