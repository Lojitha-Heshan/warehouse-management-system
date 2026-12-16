package com.scwms.fulfilment.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.fulfilment.domain.OrderStatus;
import com.scwms.fulfilment.dto.CreateOrderRequest;
import com.scwms.fulfilment.dto.CustomerOrderResponse;
import com.scwms.fulfilment.dto.DispatchOrderRequest;
import com.scwms.fulfilment.dto.ShipmentResponse;
import com.scwms.fulfilment.service.OrderFulfilmentService;
import com.scwms.fulfilment.service.ShipmentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderFulfilmentService orderFulfilmentService;
    private final ShipmentService shipmentService;

    public OrderController(OrderFulfilmentService orderFulfilmentService, ShipmentService shipmentService) {
        this.orderFulfilmentService = orderFulfilmentService;
        this.shipmentService = shipmentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'ORDER_CLERK')")
    public CustomerOrderResponse create(@Valid @RequestBody CreateOrderRequest request) {
        return orderFulfilmentService.createOrder(request);
    }

    @PostMapping("/{id}/reserve")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR')")
    public CustomerOrderResponse reserve(@PathVariable UUID id) {
        return orderFulfilmentService.reserveOrder(id);
    }

    @PostMapping("/{id}/dispatch")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'FULFILMENT_OPERATOR')")
    public ShipmentResponse dispatch(@PathVariable UUID id, @Valid @RequestBody DispatchOrderRequest request) {
        return shipmentService.dispatchOrder(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'ORDER_CLERK')")
    public CustomerOrderResponse cancel(@PathVariable UUID id) {
        return orderFulfilmentService.cancelOrder(id);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public CustomerOrderResponse getById(@PathVariable UUID id) {
        return orderFulfilmentService.getById(id);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<CustomerOrderResponse> list(
            @RequestParam(required = false) OrderStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return orderFulfilmentService.list(status, pageable);
    }
}