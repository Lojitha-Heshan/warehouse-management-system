package com.scwms.procurement.controller;

import com.scwms.procurement.domain.PurchaseOrderStatus;
import com.scwms.procurement.dto.CreatePurchaseOrderRequest;
import com.scwms.procurement.dto.PurchaseOrderResponse;
import com.scwms.procurement.dto.ReceivePurchaseOrderRequest;
import com.scwms.procurement.dto.UpdatePurchaseOrderRequest;
import com.scwms.procurement.service.PurchaseOrderService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/purchase-orders")
public class PurchaseOrderController {
    private final PurchaseOrderService purchaseOrderService;

    public PurchaseOrderController(PurchaseOrderService purchaseOrderService) {
        this.purchaseOrderService = purchaseOrderService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<PurchaseOrderResponse> createPurchaseOrder(
            @Valid @RequestBody CreatePurchaseOrderRequest request
    ) {
        PurchaseOrderResponse created = purchaseOrderService.createPurchaseOrder(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_STAFF')")
    public ResponseEntity<PurchaseOrderResponse> getPurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(purchaseOrderService.getPurchaseOrderById(id));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_STAFF')")
    public ResponseEntity<Page<PurchaseOrderResponse>> listPurchaseOrders(
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) UUID supplierId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(purchaseOrderService.listPurchaseOrders(status, supplierId, pageable));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<PurchaseOrderResponse> updateDraftPurchaseOrder(
            @PathVariable UUID id,
            @Valid @RequestBody UpdatePurchaseOrderRequest request
    ) {
        return ResponseEntity.ok(purchaseOrderService.updateDraftPurchaseOrder(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<PurchaseOrderResponse> submitPurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(purchaseOrderService.submitPurchaseOrder(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER')")
    public ResponseEntity<PurchaseOrderResponse> approvePurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(purchaseOrderService.approvePurchaseOrder(id));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'WAREHOUSE_OPERATOR')")
    public ResponseEntity<PurchaseOrderResponse> receivePurchaseOrder(
            @PathVariable UUID id,
            @Valid @RequestBody ReceivePurchaseOrderRequest request
    ) {
        return ResponseEntity.ok(purchaseOrderService.receivePurchaseOrder(id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT_MANAGER')")
    public ResponseEntity<PurchaseOrderResponse> cancelPurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(purchaseOrderService.cancelPurchaseOrder(id));
    }
}