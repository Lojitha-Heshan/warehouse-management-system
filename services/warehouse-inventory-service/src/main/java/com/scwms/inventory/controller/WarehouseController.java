package com.scwms.inventory.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.inventory.domain.WarehouseStatus;
import com.scwms.inventory.dto.CreateWarehouseRequest;
import com.scwms.inventory.dto.UpdateWarehouseRequest;
import com.scwms.inventory.dto.WarehouseResponse;
import com.scwms.inventory.service.WarehouseService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/warehouses")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public WarehouseResponse create(@Valid @RequestBody CreateWarehouseRequest request) {
        return warehouseService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public WarehouseResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateWarehouseRequest request) {
        return warehouseService.update(id, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public WarehouseResponse getById(@PathVariable UUID id) {
        return warehouseService.getById(id);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<WarehouseResponse> list(
            @RequestParam(required = false) WarehouseStatus status,
            @PageableDefault(size = 20, sort = "code") Pageable pageable
    ) {
        return warehouseService.list(status, pageable);
    }
}