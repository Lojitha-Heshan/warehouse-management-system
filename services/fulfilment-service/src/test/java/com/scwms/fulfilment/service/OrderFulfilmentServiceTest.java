package com.scwms.fulfilment.service;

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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderFulfilmentServiceTest {

    @Mock
    private CustomerOrderRepository orderRepository;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private OrderFulfilmentService service;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private CustomerOrder orderWithTwoLines(UUID whId, UUID item1, UUID item2) {
        CustomerOrder order = new CustomerOrder(
                "ORD-100", "Acme", "ops@acme.test", "Colombo", whId, "note", "heshan"
        );
        order.addLine(new CustomerOrderLine(item1, "SKU-1", "Item 1", 2, BigDecimal.TEN));
        order.addLine(new CustomerOrderLine(item2, "SKU-2", "Item 2", 5, BigDecimal.ONE));
        return order;
    }

    @Test
    void createOrder_normalizesFieldsUsesCurrentUserAndAudits() {
        Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("u1").claim("preferred_username", "heshan").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        UUID whId = UUID.randomUUID();
        when(orderRepository.existsByOrderNumberIgnoreCase("ORD-99")).thenReturn(false);
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerOrderResponse response = service.createOrder(new CreateOrderRequest(
                "  ord-99  ", "  Acme  ", "a@b.test", "  Addr  ", whId, "urgent",
                List.of(new CreateOrderLineRequest(UUID.randomUUID(), " sku-a ", " Bolt ", 3, new BigDecimal("4.00")))
        ));

        assertEquals("ORD-99", response.orderNumber());
        assertEquals("Acme", response.customerName());
        assertEquals("Addr", response.shippingAddress());
        assertEquals("heshan", response.createdBy());
        assertEquals("SKU-A", response.lines().get(0).sku());
        assertEquals("Bolt", response.lines().get(0).itemName());
        assertEquals(0, new BigDecimal("12.00").compareTo(response.totalAmount()));
        verify(auditService).log(eq("CREATE_CUSTOMER_ORDER"), eq("CUSTOMER_ORDER"), eq(response.id().toString()), eq("SUCCESS"), contains("lines=1"));
    }

    @Test
    void createOrder_duplicateOrderNumber_throwsConflict() {
        when(orderRepository.existsByOrderNumberIgnoreCase("ORD-DUP")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> service.createOrder(new CreateOrderRequest(
                "ord-dup", "Acme", null, "Addr", UUID.randomUUID(), null, List.of()
        )));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("ORDER_NUMBER_EXISTS", ex.getCode());
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void reserveOrder_whenAllLinesSucceed_marksReservedAndAudits() {
        UUID whId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        CustomerOrder order = orderWithTwoLines(whId, item1, item2);
        when(orderRepository.findWithLinesById(order.getId())).thenReturn(Optional.of(order));
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerOrderResponse response = service.reserveOrder(order.getId());

        assertEquals(OrderStatus.RESERVED, response.status());
        verify(inventoryClient).reserveStock(eq("ORD-100"), eq(whId), eq(item1), eq(2), anyString());
        verify(inventoryClient).reserveStock(eq("ORD-100"), eq(whId), eq(item2), eq(5), anyString());
        verify(auditService).log(eq("RESERVE_CUSTOMER_ORDER"), eq("CUSTOMER_ORDER"), eq(order.getId().toString()), eq("SUCCESS"), anyString());
    }

    @Test
    void reserveOrder_whenSecondLineFails_compensatesFirstLineSwallowsCompensationErrorAndRethrowsOriginal() {
        UUID whId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        CustomerOrder order = orderWithTwoLines(whId, item1, item2);
        when(orderRepository.findWithLinesById(order.getId())).thenReturn(Optional.of(order));
        doNothing().when(inventoryClient).reserveStock(eq("ORD-100"), eq(whId), eq(item1), eq(2), anyString());
        doThrow(ApiException.conflict("OUT_OF_STOCK", "Insufficient stock"))
                .when(inventoryClient).reserveStock(eq("ORD-100"), eq(whId), eq(item2), eq(5), anyString());
        doThrow(new RuntimeException("release timeout"))
                .when(inventoryClient).releaseReservation(eq("ORD-100"), eq(whId), eq(item1), eq(2), anyString());

        ApiException ex = assertThrows(ApiException.class, () -> service.reserveOrder(order.getId()));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("OUT_OF_STOCK", ex.getCode());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(inventoryClient).releaseReservation(eq("ORD-100"), eq(whId), eq(item1), eq(2), contains("Compensation"));
        verify(inventoryClient, never()).releaseReservation(eq("ORD-100"), eq(whId), eq(item2), eq(5), anyString());
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void reserveOrder_missingOrNonPending_throwsExpectedApiExceptions() {
        UUID missingId = UUID.randomUUID();
        when(orderRepository.findWithLinesById(missingId)).thenReturn(Optional.empty());
        ApiException notFound = assertThrows(ApiException.class, () -> service.reserveOrder(missingId));
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
        assertEquals("ORDER_NOT_FOUND", notFound.getCode());

        CustomerOrder reserved = orderWithTwoLines(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        reserved.markReserved();
        when(orderRepository.findWithLinesById(reserved.getId())).thenReturn(Optional.of(reserved));
        ApiException invalid = assertThrows(ApiException.class, () -> service.reserveOrder(reserved.getId()));
        assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatus());
        assertEquals("INVALID_ORDER_STATE", invalid.getCode());
        verifyNoInteractions(inventoryClient);
    }

    @Test
    void cancelOrder_pendingSkipsInventory_reservedReleasesAllLines_dispatchedThrows() {
        CustomerOrder pending = orderWithTwoLines(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(orderRepository.findWithLinesById(pending.getId())).thenReturn(Optional.of(pending));
        when(orderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals(OrderStatus.CANCELLED, service.cancelOrder(pending.getId()).status());
        verifyNoInteractions(inventoryClient);

        UUID whId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        CustomerOrder reserved = orderWithTwoLines(whId, item1, item2);
        reserved.markReserved();
        when(orderRepository.findWithLinesById(reserved.getId())).thenReturn(Optional.of(reserved));
        assertEquals(OrderStatus.CANCELLED, service.cancelOrder(reserved.getId()).status());
        verify(inventoryClient).releaseReservation(eq("ORD-100"), eq(whId), eq(item1), eq(2), contains("cancellation"));
        verify(inventoryClient).releaseReservation(eq("ORD-100"), eq(whId), eq(item2), eq(5), contains("cancellation"));

        CustomerOrder dispatched = orderWithTwoLines(whId, item1, item2);
        dispatched.markReserved();
        dispatched.markDispatched();
        when(orderRepository.findWithLinesById(dispatched.getId())).thenReturn(Optional.of(dispatched));
        ApiException ex = assertThrows(ApiException.class, () -> service.cancelOrder(dispatched.getId()));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_ORDER_STATE", ex.getCode());
    }

    @Test
    void getById_andList_delegateProperly() {
        CustomerOrder order = orderWithTwoLines(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(orderRepository.findWithLinesById(order.getId())).thenReturn(Optional.of(order));
        assertEquals("ORD-100", service.getById(order.getId()).orderNumber());

        UUID missing = UUID.randomUUID();
        when(orderRepository.findWithLinesById(missing)).thenReturn(Optional.empty());
        assertEquals("ORDER_NOT_FOUND", assertThrows(ApiException.class, () -> service.getById(missing)).getCode());

        Pageable pageable = PageRequest.of(0, 10);
        Page<CustomerOrder> page = new PageImpl<>(List.of(order), pageable, 1);
        when(orderRepository.findByStatus(OrderStatus.PENDING, pageable)).thenReturn(page);
        when(orderRepository.findAll(pageable)).thenReturn(page);

        PageResponse<CustomerOrderResponse> filtered = service.list(OrderStatus.PENDING, pageable);
        PageResponse<CustomerOrderResponse> all = service.list(null, pageable);
        assertNotNull(filtered);
        assertNotNull(all);
        verify(orderRepository).findByStatus(OrderStatus.PENDING, pageable);
        verify(orderRepository).findAll(pageable);
    }
}
