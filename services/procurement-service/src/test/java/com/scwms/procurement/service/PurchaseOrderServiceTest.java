package com.scwms.procurement.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.procurement.client.InventoryClient;
import com.scwms.procurement.domain.PurchaseOrder;
import com.scwms.procurement.domain.PurchaseOrderLine;
import com.scwms.procurement.domain.PurchaseOrderStatus;
import com.scwms.procurement.domain.Supplier;
import com.scwms.procurement.dto.PurchaseOrderResponse;
import com.scwms.procurement.dto.ReceivePurchaseOrderRequest;
import com.scwms.procurement.repository.PurchaseOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderServiceTest {

    @Mock
    private PurchaseOrderRepository purchaseOrderRepository;

    @Mock
    private SupplierService supplierService;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private PurchaseOrderService purchaseOrderService;

    @Test
    void receivePurchaseOrder_allLinesSucceed_updatesPoWithoutReversal() {
        UUID poId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();

        PurchaseOrder po = approvedPo(poId, warehouseId,
                new PurchaseOrderLine("SKU-1", "Item One", 5, new BigDecimal("10.00")),
                new PurchaseOrderLine("SKU-2", "Item Two", 3, new BigDecimal("20.00")));

        when(purchaseOrderRepository.findDetailedById(poId)).thenReturn(Optional.of(po));
        when(inventoryClient.resolveItemIdBySku("SKU-1")).thenReturn(item1);
        when(inventoryClient.resolveItemIdBySku("SKU-2")).thenReturn(item2);

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest(
                "GRN-OK-001",
                "Full delivery",
                List.of(
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-1", 5),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-2", 3)
                )
        );

        PurchaseOrderResponse response = purchaseOrderService.receivePurchaseOrder(poId, request);

        assertNotNull(response);
        assertEquals(PurchaseOrderStatus.RECEIVED, po.getStatus());
        assertEquals(5, po.getLines().get(0).getReceivedQty());
        assertEquals(3, po.getLines().get(1).getReceivedQty());
        verify(inventoryClient, never()).recordInboundReversal(anyString(), eq(warehouseId), eq(item1), eq(5), anyString());
        verify(inventoryClient, never()).recordInboundReversal(anyString(), eq(warehouseId), eq(item2), eq(3), anyString());
        verify(auditService).log(eq("PO_RECEIVED"), eq("PurchaseOrder"), eq(poId.toString()), eq("SUCCESS"), contains("GRN-OK-001"));
        verify(auditService, never()).logInNewTransaction(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void receivePurchaseOrder_thirdLineFails_compensatesPreviousLinesInLifoAndRethrows() {
        UUID poId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        UUID item3 = UUID.randomUUID();

        PurchaseOrder po = approvedPo(poId, warehouseId,
                new PurchaseOrderLine("SKU-1", "Item One", 5, new BigDecimal("10.00")),
                new PurchaseOrderLine("SKU-2", "Item Two", 3, new BigDecimal("20.00")),
                new PurchaseOrderLine("SKU-3", "Item Three", 2, new BigDecimal("30.00")));

        ApiException line3Failure = new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "INVENTORY_SERVICE_UNAVAILABLE",
                "Inventory service timeout"
        );

        when(purchaseOrderRepository.findDetailedById(poId)).thenReturn(Optional.of(po));
        when(inventoryClient.resolveItemIdBySku("SKU-1")).thenReturn(item1);
        when(inventoryClient.resolveItemIdBySku("SKU-2")).thenReturn(item2);
        when(inventoryClient.resolveItemIdBySku("SKU-3")).thenReturn(item3);
        lenient().doThrow(line3Failure).when(inventoryClient)
                .recordInboundReceipt(eq("GRN-TEST-001"), eq(warehouseId), eq(item3), eq(2), anyString());

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest(
                "GRN-TEST-001",
                "Multi-line test",
                List.of(
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-1", 5),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-2", 3),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-3", 2)
                )
        );

        ApiException thrown = assertThrows(ApiException.class,
                () -> purchaseOrderService.receivePurchaseOrder(poId, request));

        assertSame(line3Failure, thrown);
        assertEquals(PurchaseOrderStatus.APPROVED, po.getStatus());
        po.getLines().forEach(line -> assertEquals(0, line.getReceivedQty()));

        InOrder order = inOrder(inventoryClient, auditService);
        order.verify(inventoryClient).recordInboundReversal(eq("GRN-TEST-001-REV"), eq(warehouseId), eq(item2), eq(3), anyString());
        order.verify(inventoryClient).recordInboundReversal(eq("GRN-TEST-001-REV"), eq(warehouseId), eq(item1), eq(5), anyString());
        order.verify(auditService).logInNewTransaction(
                eq("PO_RECEIVE_ROLLED_BACK"),
                eq("PurchaseOrder"),
                eq(poId.toString()),
                eq("COMPENSATED"),
                contains("reversed=[SKU-2x3, SKU-1x5]")
        );
        verify(auditService, never()).log(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void receivePurchaseOrder_reversalFails_attemptsRemainingLinesAndFlagsManualReconciliation() {
        UUID poId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        UUID item3 = UUID.randomUUID();

        PurchaseOrder po = approvedPo(poId, warehouseId,
                new PurchaseOrderLine("SKU-1", "Item One", 5, new BigDecimal("10.00")),
                new PurchaseOrderLine("SKU-2", "Item Two", 3, new BigDecimal("20.00")),
                new PurchaseOrderLine("SKU-3", "Item Three", 2, new BigDecimal("30.00")));

        when(purchaseOrderRepository.findDetailedById(poId)).thenReturn(Optional.of(po));
        when(inventoryClient.resolveItemIdBySku("SKU-1")).thenReturn(item1);
        when(inventoryClient.resolveItemIdBySku("SKU-2")).thenReturn(item2);
        when(inventoryClient.resolveItemIdBySku("SKU-3")).thenReturn(item3);
        lenient().doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SYNC_FAILED", "Remote 502"))
                .when(inventoryClient)
                .recordInboundReceipt(eq("GRN-FAIL-001"), eq(warehouseId), eq(item3), eq(2), anyString());
        lenient().doThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVENTORY_SYNC_FAILED", "Insufficient unreserved stock"))
                .when(inventoryClient)
                .recordInboundReversal(eq("GRN-FAIL-001-REV"), eq(warehouseId), eq(item2), eq(3), anyString());

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest(
                "GRN-FAIL-001",
                "Partial compensation failure",
                List.of(
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-1", 5),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-2", 3),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-3", 2)
                )
        );

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> purchaseOrderService.receivePurchaseOrder(poId, request));

        assertInstanceOf(ApiException.class, thrown);
        assertTrue(thrown.getMessage().contains("Manual inventory reconciliation required"));
        assertTrue(thrown.getMessage().contains("SKU-2x3"));
        assertEquals(PurchaseOrderStatus.APPROVED, po.getStatus());
        po.getLines().forEach(line -> assertEquals(0, line.getReceivedQty()));

        verify(inventoryClient).recordInboundReversal(eq("GRN-FAIL-001-REV"), eq(warehouseId), eq(item1), eq(5), anyString());
        verify(auditService).logInNewTransaction(
                eq("PO_RECEIVE_COMP_FAILED"),
                eq("PurchaseOrder"),
                eq(poId.toString()),
                eq("FAILED"),
                contains("failedReversals=[SKU-2x3]")
        );
    }

    @Test
    void receivePurchaseOrder_firstLineFails_skipsCompensation() {
        UUID poId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();

        PurchaseOrder po = approvedPo(poId, warehouseId,
                new PurchaseOrderLine("SKU-1", "Item One", 4, new BigDecimal("10.00")),
                new PurchaseOrderLine("SKU-2", "Item Two", 1, new BigDecimal("15.00")));

        ApiException line1Failure = new ApiException(
                HttpStatus.BAD_GATEWAY,
                "INVENTORY_SYNC_FAILED",
                "Gateway error"
        );

        when(purchaseOrderRepository.findDetailedById(poId)).thenReturn(Optional.of(po));
        when(inventoryClient.resolveItemIdBySku("SKU-1")).thenReturn(item1);
        when(inventoryClient.resolveItemIdBySku("SKU-2")).thenReturn(item2);
        doThrow(line1Failure).when(inventoryClient)
                .recordInboundReceipt(eq("GRN-FIRST-FAIL"), eq(warehouseId), eq(item1), eq(4), anyString());

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest(
                "GRN-FIRST-FAIL",
                null,
                List.of(
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-1", 4),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-2", 1)
                )
        );

        ApiException thrown = assertThrows(ApiException.class,
                () -> purchaseOrderService.receivePurchaseOrder(poId, request));

        assertSame(line1Failure, thrown);
        assertEquals(PurchaseOrderStatus.APPROVED, po.getStatus());
        verify(inventoryClient, never()).recordInboundReversal(anyString(), eq(warehouseId), eq(item1), eq(4), anyString());
        verify(auditService, never()).logInNewTransaction(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void receivePurchaseOrder_maxLengthGrnNumber_clampsReversalRefTo64Chars() {
        UUID poId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        String longGrn = "G".repeat(64);
        String expectedRevRef = longGrn.substring(0, 60) + "-REV";

        PurchaseOrder po = approvedPo(poId, warehouseId,
                new PurchaseOrderLine("SKU-1", "Item One", 4, new BigDecimal("10.00")),
                new PurchaseOrderLine("SKU-2", "Item Two", 1, new BigDecimal("15.00")));

        when(purchaseOrderRepository.findDetailedById(poId)).thenReturn(Optional.of(po));
        when(inventoryClient.resolveItemIdBySku("SKU-1")).thenReturn(item1);
        when(inventoryClient.resolveItemIdBySku("SKU-2")).thenReturn(item2);
        lenient().doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "INVENTORY_SYNC_FAILED", "Remote error"))
                .when(inventoryClient)
                .recordInboundReceipt(eq(longGrn), eq(warehouseId), eq(item2), eq(1), anyString());

        ReceivePurchaseOrderRequest request = new ReceivePurchaseOrderRequest(
                longGrn,
                "Long GRN clamp test",
                List.of(
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-1", 4),
                        new ReceivePurchaseOrderRequest.ReceiveLine("SKU-2", 1)
                )
        );

        assertThrows(ApiException.class, () -> purchaseOrderService.receivePurchaseOrder(poId, request));

        assertEquals(64, expectedRevRef.length());
        verify(inventoryClient).recordInboundReversal(eq(expectedRevRef), eq(warehouseId), eq(item1), eq(4), anyString());
    }

    private PurchaseOrder approvedPo(UUID poId, UUID warehouseId, PurchaseOrderLine... lines) {
        Supplier supplier = new Supplier("SUP-01", "Test Supplier", "sup@example.com", "0112233445", "Colombo");
        ReflectionTestUtils.setField(supplier, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(supplier, "createdAt", Instant.now());
        ReflectionTestUtils.setField(supplier, "updatedAt", Instant.now());

        PurchaseOrder po = new PurchaseOrder(
                "PO-TEST-001",
                supplier,
                warehouseId,
                LocalDate.now().plusDays(7),
                "USD",
                "Test PO",
                "tester"
        );
        for (PurchaseOrderLine line : lines) {
            ReflectionTestUtils.setField(line, "id", UUID.randomUUID());
            po.addLine(line);
        }
        po.submit();
        po.approve("approver");

        ReflectionTestUtils.setField(po, "id", poId);
        ReflectionTestUtils.setField(po, "createdAt", Instant.now());
        ReflectionTestUtils.setField(po, "updatedAt", Instant.now());
        ReflectionTestUtils.setField(po, "version", 0L);
        return po;
    }
}