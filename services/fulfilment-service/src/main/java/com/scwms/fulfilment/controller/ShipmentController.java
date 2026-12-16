package com.scwms.fulfilment.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.fulfilment.domain.ShipmentStatus;
import com.scwms.fulfilment.dto.ShipmentResponse;
import com.scwms.fulfilment.dto.UpdateShipmentStatusRequest;
import com.scwms.fulfilment.service.ShipmentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {

    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ShipmentResponse getById(@PathVariable UUID id) {
        return shipmentService.getById(id);
    }

    @GetMapping("/order/{orderId}")
    @PreAuthorize("isAuthenticated()")
    public ShipmentResponse getByOrderId(@PathVariable UUID orderId) {
        return shipmentService.getByOrderId(orderId);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR')")
    public ShipmentResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateShipmentStatusRequest request
    ) {
        return shipmentService.updateStatus(id, request);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<ShipmentResponse> list(
            @RequestParam(required = false) ShipmentStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return shipmentService.list(status, pageable);
    }
}