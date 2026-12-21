package com.scwms.procurement.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcurementDomainTest {

    private Supplier newSupplier() {
        return new Supplier("  sup-01  ", "  Acme Supplies  ", "  OPS@ACME.TEST  ", "  +94 11 222  ", "  Colombo 07  ");
    }

    @Test
    void supplier_normalizesFieldsUpdatesDetailsAndChangesStatus() {
        Supplier supplier = newSupplier();
        assertEquals("SUP-01", supplier.getCode());
        assertEquals("Acme Supplies", supplier.getName());
        assertEquals("ops@acme.test", supplier.getContactEmail());
        assertEquals("+94 11 222", supplier.getPhone());
        assertEquals("Colombo 07", supplier.getAddress());
        assertEquals(SupplierStatus.ACTIVE, supplier.getStatus());
        assertTrue(supplier.isActive());

        supplier.updateDetails("  New Name ", "  BILLING@ACME.TEST ", null, null);
        assertEquals("New Name", supplier.getName());
        assertEquals("billing@acme.test", supplier.getContactEmail());
        assertNull(supplier.getPhone());
        assertNull(supplier.getAddress());

        supplier.changeStatus(SupplierStatus.SUSPENDED);
        assertFalse(supplier.isActive());
        supplier.changeStatus(SupplierStatus.INACTIVE);
        assertFalse(supplier.isActive());
        supplier.changeStatus(SupplierStatus.ACTIVE);
        assertTrue(supplier.isActive());
    }

    @Test
    void purchaseOrderStatus_flagsEditableAndTerminalStates() {
        assertTrue(PurchaseOrderStatus.DRAFT.isEditable());
        assertFalse(PurchaseOrderStatus.SUBMITTED.isEditable());
        assertFalse(PurchaseOrderStatus.APPROVED.isEditable());
        assertFalse(PurchaseOrderStatus.PARTIALLY_RECEIVED.isEditable());
        assertFalse(PurchaseOrderStatus.RECEIVED.isEditable());
        assertFalse(PurchaseOrderStatus.CANCELLED.isEditable());

        assertFalse(PurchaseOrderStatus.DRAFT.isTerminal());
        assertFalse(PurchaseOrderStatus.SUBMITTED.isTerminal());
        assertFalse(PurchaseOrderStatus.APPROVED.isTerminal());
        assertFalse(PurchaseOrderStatus.PARTIALLY_RECEIVED.isTerminal());
        assertTrue(PurchaseOrderStatus.RECEIVED.isTerminal());
        assertTrue(PurchaseOrderStatus.CANCELLED.isTerminal());
    }

    @Test
    void purchaseOrderLine_validatesInputsScalesPricesAndTracksReceipts() {
        assertThrows(IllegalArgumentException.class,
                () -> new PurchaseOrderLine("SKU-1", "Item", 0, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> new PurchaseOrderLine("SKU-1", "Item", -2, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> new PurchaseOrderLine("SKU-1", "Item", 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> new PurchaseOrderLine("SKU-1", "Item", 1, new BigDecimal("-0.01")));

        PurchaseOrderLine line = new PurchaseOrderLine("  sku-10  ", "  Steel Bolt  ", 3, new BigDecimal("10.125"));
        assertEquals("SKU-10", line.getSku());
        assertEquals("Steel Bolt", line.getProductName());
        assertEquals(new BigDecimal("10.13"), line.getUnitPrice());
        assertEquals(new BigDecimal("30.39"), line.getLineTotal());
        assertEquals(3, line.getRemainingQty());
        assertFalse(line.isFullyReceived());

        assertThrows(IllegalArgumentException.class, () -> line.recordReceipt(0));
        assertThrows(IllegalArgumentException.class, () -> line.recordReceipt(-1));
        assertThrows(IllegalStateException.class, () -> line.recordReceipt(4));

        line.recordReceipt(1);
        assertEquals(1, line.getReceivedQty());
        assertEquals(2, line.getRemainingQty());
        assertFalse(line.isFullyReceived());

        line.recordReceipt(2);
        assertEquals(3, line.getReceivedQty());
        assertEquals(0, line.getRemainingQty());
        assertTrue(line.isFullyReceived());
    }

    @Test
    void purchaseOrder_managesDraftEditsTotalsAndValidLifecycleTransitions() {
        UUID whId = UUID.randomUUID();
        LocalDate dueDate = LocalDate.of(2026, 12, 30);
        PurchaseOrder po = new PurchaseOrder("  po-100  ", newSupplier(), whId, dueDate, "   ", "  initial note  ", "heshan");

        assertEquals("PO-100", po.getPoNumber());
        assertEquals("USD", po.getCurrency());
        assertEquals("initial note", po.getNotes());
        assertEquals(PurchaseOrderStatus.DRAFT, po.getStatus());
        assertEquals(new BigDecimal("0.00"), po.getTotalAmount());

        assertThrows(IllegalStateException.class, po::submit);
        assertThrows(IllegalStateException.class, () -> po.approve("mgr"));
        assertThrows(IllegalStateException.class, po::refreshReceiptStatus);

        PurchaseOrderLine line1 = new PurchaseOrderLine("sku-1", "Bolt", 2, new BigDecimal("12.50"));
        PurchaseOrderLine line2 = new PurchaseOrderLine("sku-2", "Nut", 5, new BigDecimal("2.00"));
        po.addLine(line1);
        po.addLine(line2);
        assertSame(po, line1.getPurchaseOrder());
        assertEquals(new BigDecimal("35.00"), po.getTotalAmount());
        assertThrows(UnsupportedOperationException.class, () -> po.getLines().add(line1));

        po.updateDraftDetails(dueDate.plusDays(2), "  ", null);
        assertEquals("USD", po.getCurrency());
        assertNull(po.getNotes());
        po.updateDraftDetails(dueDate.plusDays(5), "  lkr ", "  revised  ");
        assertEquals("LKR", po.getCurrency());
        assertEquals("revised", po.getNotes());

        po.clearLines();
        assertTrue(po.getLines().isEmpty());
        assertEquals(new BigDecimal("0.00"), po.getTotalAmount());

        PurchaseOrderLine l1 = new PurchaseOrderLine("sku-1", "Bolt", 2, new BigDecimal("10.00"));
        PurchaseOrderLine l2 = new PurchaseOrderLine("sku-2", "Nut", 2, new BigDecimal("5.00"));
        po.addLine(l1);
        po.addLine(l2);
        assertEquals(new BigDecimal("30.00"), po.getTotalAmount());

        po.submit();
        assertEquals(PurchaseOrderStatus.SUBMITTED, po.getStatus());
        assertThrows(IllegalStateException.class, () -> po.addLine(line1));
        assertThrows(IllegalStateException.class, po::clearLines);
        assertThrows(IllegalStateException.class, () -> po.updateDraftDetails(dueDate, "USD", "x"));
        assertThrows(IllegalStateException.class, po::submit);

        po.approve("manager1");
        assertEquals(PurchaseOrderStatus.APPROVED, po.getStatus());
        assertEquals("manager1", po.getApprovedBy());
        assertThrows(IllegalStateException.class, () -> po.approve("manager2"));

        po.refreshReceiptStatus();
        assertEquals(PurchaseOrderStatus.APPROVED, po.getStatus());

        l1.recordReceipt(1);
        po.refreshReceiptStatus();
        assertEquals(PurchaseOrderStatus.PARTIALLY_RECEIVED, po.getStatus());
        assertThrows(IllegalStateException.class, po::cancel);

        l1.recordReceipt(1);
        l2.recordReceipt(2);
        po.refreshReceiptStatus();
        assertEquals(PurchaseOrderStatus.RECEIVED, po.getStatus());
        assertThrows(IllegalStateException.class, po::cancel);
    }

    @Test
    void purchaseOrder_cancel_allowedFromDraftSubmittedApprovedAndBlockedFromCancelled() {
        PurchaseOrder draft = new PurchaseOrder("PO-D", newSupplier(), UUID.randomUUID(), null, "USD", null, "heshan");
        draft.cancel();
        assertEquals(PurchaseOrderStatus.CANCELLED, draft.getStatus());
        assertThrows(IllegalStateException.class, draft::cancel);

        PurchaseOrder submitted = new PurchaseOrder("PO-S", newSupplier(), UUID.randomUUID(), null, "USD", null, "heshan");
        submitted.addLine(new PurchaseOrderLine("SKU-1", "Item", 1, BigDecimal.TEN));
        submitted.submit();
        submitted.cancel();
        assertEquals(PurchaseOrderStatus.CANCELLED, submitted.getStatus());

        PurchaseOrder approved = new PurchaseOrder("PO-A", newSupplier(), UUID.randomUUID(), null, "USD", null, "heshan");
        approved.addLine(new PurchaseOrderLine("SKU-1", "Item", 1, BigDecimal.TEN));
        approved.submit();
        approved.approve("mgr");
        approved.cancel();
        assertEquals(PurchaseOrderStatus.CANCELLED, approved.getStatus());
    }
}
