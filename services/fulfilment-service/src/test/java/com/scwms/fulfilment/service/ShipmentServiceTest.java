package com.scwms.fulfilment.service;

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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private CustomerOrderRepository orderRepository;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private NotificationServiceClient notificationClient;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private ShipmentService shipmentService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private CustomerOrder reservedOrder(UUID whId, UUID itemId) {
        CustomerOrder order = new CustomerOrder(
                "ORD-200", "Acme", "ops@acme.test", "Colombo", whId, null, "heshan"
        );
        order.addLine(new CustomerOrderLine(itemId, "SKU-1", "Bolt", 4, BigDecimal.TEN));
        order.markReserved();
        return order;
    }

    @Test
    void dispatchOrder_dispatchesStockSavesShipmentNotifiesAndAudits() {
        Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("u1").claim("preferred_username", "heshan").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        CustomerOrder order = reservedOrder(whId, itemId);

        when(orderRepository.findWithLinesById(order.getId())).thenReturn(Optional.of(order));
        when(shipmentRepository.existsByOrderId(order.getId())).thenReturn(false);
        when(shipmentRepository.existsByShipmentNumberIgnoreCase("SHP-1")).thenReturn(false);
        when(shipmentRepository.existsByTrackingNumberIgnoreCase("TRK-1")).thenReturn(false);
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(notificationClient.sendOrderDispatchedNotification(any(Shipment.class))).thenReturn(true);

        ShipmentResponse response = shipmentService.dispatchOrder(
                order.getId(),
                new DispatchOrderRequest("  shp-1  ", "  DHL  ", "  trk-1  ")
        );

        assertEquals("SHP-1", response.shipmentNumber());
        assertEquals("DHL", response.carrier());
        assertEquals("TRK-1", response.trackingNumber());
        assertEquals(ShipmentStatus.DISPATCHED, response.status());
        assertEquals("heshan", response.dispatchedBy());
        assertEquals(OrderStatus.DISPATCHED, order.getStatus());
        verify(inventoryClient).dispatchReservedStock(eq("SHP-1"), eq(whId), eq(itemId), eq(4), anyString());
        verify(auditService).log(eq("DISPATCH_SHIPMENT"), eq("SHIPMENT"), eq(response.id().toString()), eq("SUCCESS"), contains("notificationSent=true"));
    }

    @Test
    void dispatchOrder_whenNotificationReturnsFalse_stillSucceedsAndAuditsFalse() {
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        CustomerOrder order = reservedOrder(whId, itemId);
        when(orderRepository.findWithLinesById(order.getId())).thenReturn(Optional.of(order));
        when(shipmentRepository.existsByOrderId(order.getId())).thenReturn(false);
        when(shipmentRepository.existsByShipmentNumberIgnoreCase("SHP-2")).thenReturn(false);
        when(shipmentRepository.existsByTrackingNumberIgnoreCase("TRK-2")).thenReturn(false);
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(notificationClient.sendOrderDispatchedNotification(any(Shipment.class))).thenReturn(false);

        ShipmentResponse response = shipmentService.dispatchOrder(
                order.getId(),
                new DispatchOrderRequest("shp-2", "FedEx", "trk-2")
        );

        assertEquals("system", response.dispatchedBy());
        verify(auditService).log(eq("DISPATCH_SHIPMENT"), eq("SHIPMENT"), eq(response.id().toString()), eq("SUCCESS"), contains("notificationSent=false"));
    }

    @Test
    void dispatchOrder_guardChecks_throwExpectedApiExceptions() {
        UUID missingId = UUID.randomUUID();
        DispatchOrderRequest req = new DispatchOrderRequest("SHP-1", "DHL", "TRK-1");
        when(orderRepository.findWithLinesById(missingId)).thenReturn(Optional.empty());
        assertEquals("ORDER_NOT_FOUND", assertThrows(ApiException.class, () -> shipmentService.dispatchOrder(missingId, req)).getCode());

        CustomerOrder pending = new CustomerOrder("ORD-1", "A", null, "Addr", UUID.randomUUID(), null, "sys");
        when(orderRepository.findWithLinesById(pending.getId())).thenReturn(Optional.of(pending));
        ApiException badState = assertThrows(ApiException.class, () -> shipmentService.dispatchOrder(pending.getId(), req));
        assertEquals(HttpStatus.BAD_REQUEST, badState.getStatus());
        assertEquals("INVALID_ORDER_STATE", badState.getCode());

        CustomerOrder reserved = reservedOrder(UUID.randomUUID(), UUID.randomUUID());
        when(orderRepository.findWithLinesById(reserved.getId())).thenReturn(Optional.of(reserved));

        when(shipmentRepository.existsByOrderId(reserved.getId())).thenReturn(true);
        assertEquals("SHIPMENT_ALREADY_EXISTS", assertThrows(ApiException.class, () -> shipmentService.dispatchOrder(reserved.getId(), req)).getCode());

        when(shipmentRepository.existsByOrderId(reserved.getId())).thenReturn(false);
        when(shipmentRepository.existsByShipmentNumberIgnoreCase("SHP-1")).thenReturn(true);
        assertEquals("SHIPMENT_NUMBER_EXISTS", assertThrows(ApiException.class, () -> shipmentService.dispatchOrder(reserved.getId(), req)).getCode());

        when(shipmentRepository.existsByShipmentNumberIgnoreCase("SHP-1")).thenReturn(false);
        when(shipmentRepository.existsByTrackingNumberIgnoreCase("TRK-1")).thenReturn(true);
        assertEquals("TRACKING_NUMBER_EXISTS", assertThrows(ApiException.class, () -> shipmentService.dispatchOrder(reserved.getId(), req)).getCode());

        verifyNoInteractions(inventoryClient, notificationClient, auditService);
    }

    @Test
    void updateStatus_inTransitKeepsOrderDispatched_deliveredMarksOrderDelivered_invalidMapsToBadRequest() {
        CustomerOrder order = reservedOrder(UUID.randomUUID(), UUID.randomUUID());
        order.markDispatched();
        Shipment shipment = new Shipment("SHP-10", order, "DHL", "TRK-10", "heshan");
        when(shipmentRepository.findWithOrderById(shipment.getId())).thenReturn(Optional.of(shipment));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse inTransit = shipmentService.updateStatus(shipment.getId(), new UpdateShipmentStatusRequest(ShipmentStatus.IN_TRANSIT));
        assertEquals(ShipmentStatus.IN_TRANSIT, inTransit.status());
        assertEquals(OrderStatus.DISPATCHED, order.getStatus());
        verify(orderRepository, never()).save(any());

        ShipmentResponse delivered = shipmentService.updateStatus(shipment.getId(), new UpdateShipmentStatusRequest(ShipmentStatus.DELIVERED));
        assertEquals(ShipmentStatus.DELIVERED, delivered.status());
        assertNotNull(delivered.deliveredAt());
        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        verify(orderRepository).save(order);

        ApiException invalid = assertThrows(ApiException.class, () ->
                shipmentService.updateStatus(shipment.getId(), new UpdateShipmentStatusRequest(ShipmentStatus.IN_TRANSIT)));
        assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatus());
        assertEquals("INVALID_SHIPMENT_TRANSITION", invalid.getCode());
    }

    @Test
    void gettersAndList_handleFoundMissingAndStatusFilter() {
        CustomerOrder order = reservedOrder(UUID.randomUUID(), UUID.randomUUID());
        Shipment shipment = new Shipment("SHP-11", order, "UPS", "TRK-11", "sys");
        when(shipmentRepository.findWithOrderById(shipment.getId())).thenReturn(Optional.of(shipment));
        when(shipmentRepository.findByOrderId(order.getId())).thenReturn(Optional.of(shipment));
        assertEquals("SHP-11", shipmentService.getById(shipment.getId()).shipmentNumber());
        assertEquals("SHP-11", shipmentService.getByOrderId(order.getId()).shipmentNumber());

        UUID missing = UUID.randomUUID();
        when(shipmentRepository.findWithOrderById(missing)).thenReturn(Optional.empty());
        when(shipmentRepository.findByOrderId(missing)).thenReturn(Optional.empty());
        assertEquals("SHIPMENT_NOT_FOUND", assertThrows(ApiException.class, () -> shipmentService.getById(missing)).getCode());
        assertEquals("SHIPMENT_NOT_FOUND", assertThrows(ApiException.class, () -> shipmentService.getByOrderId(missing)).getCode());
        assertEquals("SHIPMENT_NOT_FOUND", assertThrows(ApiException.class, () ->
                shipmentService.updateStatus(missing, new UpdateShipmentStatusRequest(ShipmentStatus.IN_TRANSIT))).getCode());

        Pageable pageable = PageRequest.of(0, 10);
        Page<Shipment> page = new PageImpl<>(List.of(shipment), pageable, 1);
        when(shipmentRepository.findByStatus(ShipmentStatus.DISPATCHED, pageable)).thenReturn(page);
        when(shipmentRepository.findAll(pageable)).thenReturn(page);

        PageResponse<ShipmentResponse> filtered = shipmentService.list(ShipmentStatus.DISPATCHED, pageable);
        PageResponse<ShipmentResponse> all = shipmentService.list(null, pageable);
        assertNotNull(filtered);
        assertNotNull(all);
        verify(shipmentRepository).findByStatus(ShipmentStatus.DISPATCHED, pageable);
        verify(shipmentRepository).findAll(pageable);
    }
}
