package com.scwms.fulfilment.service;

import com.scwms.common.CurrentUser;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.fulfilment.client.InventoryClient;
import com.scwms.fulfilment.client.NotificationServiceClient;
import com.scwms.fulfilment.domain.OrderStatus;
import com.scwms.fulfilment.domain.ShipmentStatus;
import com.scwms.fulfilment.dto.DispatchOrderRequest;
import com.scwms.fulfilment.dto.ShipmentResponse;
import com.scwms.fulfilment.dto.UpdateShipmentStatusRequest;
import com.scwms.fulfilment.entity.CustomerOrder;
import com.scwms.fulfilment.entity.CustomerOrderLine;
import com.scwms.fulfilment.entity.Shipment;
import com.scwms.fulfilment.repository.CustomerOrderRepository;
import com.scwms.fulfilment.repository.ShipmentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final CustomerOrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final NotificationServiceClient notificationClient;
    private final AuditService auditService;

    public ShipmentService(
            ShipmentRepository shipmentRepository,
            CustomerOrderRepository orderRepository,
            InventoryClient inventoryClient,
            NotificationServiceClient notificationClient,
            AuditService auditService
    ) {
        this.shipmentRepository = shipmentRepository;
        this.orderRepository = orderRepository;
        this.inventoryClient = inventoryClient;
        this.notificationClient = notificationClient;
        this.auditService = auditService;
    }

    @Transactional
    public ShipmentResponse dispatchOrder(UUID orderId, DispatchOrderRequest req) {
        CustomerOrder order = orderRepository.findWithLinesById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "Customer order not found: " + orderId));

        if (order.getStatus() != OrderStatus.RESERVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ORDER_STATE",
                    "Only RESERVED orders can be dispatched. Current status: " + order.getStatus());
        }

        if (shipmentRepository.existsByOrderId(order.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "SHIPMENT_ALREADY_EXISTS",
                    "A shipment already exists for order " + order.getOrderNumber());
        }

        String shipmentNumber = req.shipmentNumber().trim().toUpperCase();
        if (shipmentRepository.existsByShipmentNumberIgnoreCase(shipmentNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "SHIPMENT_NUMBER_EXISTS",
                    "Shipment number '" + shipmentNumber + "' already exists");
        }

        String trackingNumber = req.trackingNumber().trim().toUpperCase();
        if (shipmentRepository.existsByTrackingNumberIgnoreCase(trackingNumber)) {
            throw new ApiException(HttpStatus.CONFLICT, "TRACKING_NUMBER_EXISTS",
                    "Tracking number '" + trackingNumber + "' already exists");
        }

        for (CustomerOrderLine line : order.getLines()) {
            inventoryClient.dispatchReservedStock(
                    shipmentNumber,
                    order.getWarehouseId(),
                    line.getItemId(),
                    line.getQuantity(),
                    "Dispatched order " + order.getOrderNumber() + " via shipment " + shipmentNumber
            );
        }

        order.markDispatched();
        orderRepository.save(order);

        String actor = CurrentUser.get().map(CurrentUser::username).orElse("system");
        Shipment shipment = new Shipment(
                shipmentNumber,
                order,
                req.carrier().trim(),
                trackingNumber,
                actor
        );
        Shipment savedShipment = shipmentRepository.save(shipment);

        boolean notificationSent = notificationClient.sendOrderDispatchedNotification(savedShipment);

        auditService.log(
                "DISPATCH_SHIPMENT",
                "SHIPMENT",
                savedShipment.getId().toString(),
                "SUCCESS",
                "Dispatched shipment " + savedShipment.getShipmentNumber()
                        + " for order " + order.getOrderNumber()
                        + " carrier=" + savedShipment.getCarrier()
                        + " tracking=" + savedShipment.getTrackingNumber()
                        + " notificationSent=" + notificationSent
        );
        return ShipmentResponse.from(savedShipment);
    }

    @Transactional
    public ShipmentResponse updateStatus(UUID shipmentId, UpdateShipmentStatusRequest req) {
        Shipment shipment = shipmentRepository.findWithOrderById(shipmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND",
                        "Shipment not found: " + shipmentId));

        try {
            shipment.updateStatus(req.status());
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SHIPMENT_TRANSITION", ex.getMessage());
        }

        if (req.status() == ShipmentStatus.DELIVERED) {
            CustomerOrder order = shipment.getOrder();
            order.markDelivered();
            orderRepository.save(order);
        }

        Shipment saved = shipmentRepository.save(shipment);
        auditService.log(
                "UPDATE_SHIPMENT_STATUS",
                "SHIPMENT",
                saved.getId().toString(),
                "SUCCESS",
                "Shipment " + saved.getShipmentNumber() + " transitioned to " + saved.getStatus()
        );
        return ShipmentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getById(UUID shipmentId) {
        Shipment shipment = shipmentRepository.findWithOrderById(shipmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND",
                        "Shipment not found: " + shipmentId));
        return ShipmentResponse.from(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getByOrderId(UUID orderId) {
        Shipment shipment = shipmentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND",
                        "No shipment found for order: " + orderId));
        return ShipmentResponse.from(shipment);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShipmentResponse> list(ShipmentStatus status, Pageable pageable) {
        Page<Shipment> page = (status != null)
                ? shipmentRepository.findByStatus(status, pageable)
                : shipmentRepository.findAll(pageable);
        return PageResponse.from(page.map(ShipmentResponse::from));
    }
}