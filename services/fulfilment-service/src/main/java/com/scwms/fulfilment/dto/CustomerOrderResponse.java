package com.scwms.fulfilment.dto;

import com.scwms.fulfilment.domain.OrderStatus;
import com.scwms.fulfilment.entity.CustomerOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomerOrderResponse(
        UUID id,
        String orderNumber,
        String customerName,
        String customerEmail,
        String shippingAddress,
        UUID warehouseId,
        OrderStatus status,
        BigDecimal totalAmount,
        String notes,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        List<OrderLineResponse> lines
) {
    public static CustomerOrderResponse from(CustomerOrder order) {
        return new CustomerOrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getShippingAddress(),
                order.getWarehouseId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getNotes(),
                order.getCreatedBy(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getLines().stream().map(OrderLineResponse::from).toList()
        );
    }
}