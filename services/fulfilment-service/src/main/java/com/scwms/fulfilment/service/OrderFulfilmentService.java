package com.scwms.fulfilment.service;

import com.scwms.common.CurrentUser;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.fulfilment.client.InventoryClient;
import com.scwms.fulfilment.domain.OrderStatus;
import com.scwms.fulfilment.dto.CreateOrderLineRequest;
import com.scwms.fulfilment.dto.CreateOrderRequest;
import com.scwms.fulfilment.dto.CustomerOrderResponse;
import com.scwms.fulfilment.entity.CustomerOrder;
import com.scwms.fulfilment.entity.CustomerOrderLine;
import com.scwms.fulfilment.repository.CustomerOrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OrderFulfilmentService {

    private final CustomerOrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final AuditService auditService;

    public OrderFulfilmentService(
            CustomerOrderRepository orderRepository,
            InventoryClient inventoryClient,
            AuditService auditService
    ) {
        this.orderRepository = orderRepository;
        this.inventoryClient = inventoryClient;
        this.auditService = auditService;
    }

    @Transactional
    public CustomerOrderResponse createOrder(CreateOrderRequest req) {
        String orderNumber = req.orderNumber().trim().toUpperCase();
        if (orderRepository.existsByOrderNumberIgnoreCase(orderNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NUMBER_EXISTS",
                    "Customer order with number '" + orderNumber + "' already exists");
        }

        String actor = CurrentUser.get().map(CurrentUser::username).orElse("system");
        CustomerOrder order = new CustomerOrder(
                orderNumber,
                req.customerName().trim(),
                req.customerEmail(),
                req.shippingAddress().trim(),
                req.warehouseId(),
                req.notes(),
                actor
        );

        for (CreateOrderLineRequest lineReq : req.lines()) {
            order.addLine(new CustomerOrderLine(
                    lineReq.itemId(),
                    lineReq.sku().trim().toUpperCase(),
                    lineReq.itemName().trim(),
                    lineReq.quantity(),
                    lineReq.unitPrice()
            ));
        }

        CustomerOrder saved = orderRepository.save(order);
        auditService.log(
                "CREATE_CUSTOMER_ORDER",
                "CUSTOMER_ORDER",
                saved.getId().toString(),
                "SUCCESS",
                "Created order " + saved.getOrderNumber() + " for " + saved.getCustomerName() + " lines=" + saved.getLines().size()
        );
        return CustomerOrderResponse.from(saved);
    }

    @Transactional
    public CustomerOrderResponse reserveOrder(UUID orderId) {
        CustomerOrder order = orderRepository.findWithLinesById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "Customer order not found: " + orderId));

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ORDER_STATE",
                    "Only PENDING orders can be reserved. Current status: " + order.getStatus());
        }

        List<CustomerOrderLine> reservedLines = new ArrayList<>();
        try {
            for (CustomerOrderLine line : order.getLines()) {
                inventoryClient.reserveStock(
                        order.getOrderNumber(),
                        order.getWarehouseId(),
                        line.getItemId(),
                        line.getQuantity(),
                        "Reserved for customer order " + order.getOrderNumber()
                );
                reservedLines.add(line);
            }
        } catch (RuntimeException ex) {
            for (CustomerOrderLine done : reservedLines) {
                try {
                    inventoryClient.releaseReservation(
                            order.getOrderNumber(),
                            order.getWarehouseId(),
                            done.getItemId(),
                            done.getQuantity(),
                            "Compensation release after partial reservation failure for " + order.getOrderNumber()
                    );
                } catch (Exception ignored) {
                }
            }
            throw ex;
        }

        order.markReserved();
        CustomerOrder saved = orderRepository.save(order);

        auditService.log(
                "RESERVE_CUSTOMER_ORDER",
                "CUSTOMER_ORDER",
                saved.getId().toString(),
                "SUCCESS",
                "Reserved stock in inventory service for order " + saved.getOrderNumber()
        );
        return CustomerOrderResponse.from(saved);
    }

    @Transactional
    public CustomerOrderResponse cancelOrder(UUID orderId) {
        CustomerOrder order = orderRepository.findWithLinesById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "Customer order not found: " + orderId));

        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.RESERVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ORDER_STATE",
                    "Cannot cancel order in status: " + order.getStatus());
        }

        if (order.getStatus() == OrderStatus.RESERVED) {
            for (CustomerOrderLine line : order.getLines()) {
                inventoryClient.releaseReservation(
                        order.getOrderNumber(),
                        order.getWarehouseId(),
                        line.getItemId(),
                        line.getQuantity(),
                        "Released reservation due to order cancellation: " + order.getOrderNumber()
                );
            }
        }

        order.markCancelled();
        CustomerOrder saved = orderRepository.save(order);

        auditService.log(
                "CANCEL_CUSTOMER_ORDER",
                "CUSTOMER_ORDER",
                saved.getId().toString(),
                "SUCCESS",
                "Cancelled order " + saved.getOrderNumber()
        );
        return CustomerOrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CustomerOrderResponse getById(UUID orderId) {
        CustomerOrder order = orderRepository.findWithLinesById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "Customer order not found: " + orderId));
        return CustomerOrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerOrderResponse> list(OrderStatus status, Pageable pageable) {
        Page<CustomerOrder> page = (status != null)
                ? orderRepository.findByStatus(status, pageable)
                : orderRepository.findAll(pageable);
        return PageResponse.from(page.map(CustomerOrderResponse::from));
    }
}