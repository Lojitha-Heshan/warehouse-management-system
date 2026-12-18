package com.scwms.procurement.service;

import com.scwms.common.CurrentUser;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.procurement.client.InventoryClient;
import com.scwms.procurement.domain.PurchaseOrder;
import com.scwms.procurement.domain.PurchaseOrderLine;
import com.scwms.procurement.domain.PurchaseOrderStatus;
import com.scwms.procurement.domain.Supplier;
import com.scwms.procurement.dto.CreatePurchaseOrderRequest;
import com.scwms.procurement.dto.PurchaseOrderLineRequest;
import com.scwms.procurement.dto.PurchaseOrderResponse;
import com.scwms.procurement.dto.ReceivePurchaseOrderRequest;
import com.scwms.procurement.dto.UpdatePurchaseOrderRequest;
import com.scwms.procurement.repository.PurchaseOrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class PurchaseOrderService {

    private static final Logger log = LoggerFactory.getLogger(PurchaseOrderService.class);
    private static final int MAX_REF_LENGTH = 64;
    private static final int MAX_REASON_LENGTH = 500;

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SupplierService supplierService;
    private final InventoryClient inventoryClient;
    private final AuditService auditService;

    public PurchaseOrderService(
            PurchaseOrderRepository purchaseOrderRepository,
            SupplierService supplierService,
            InventoryClient inventoryClient,
            AuditService auditService
    ) {
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.supplierService = supplierService;
        this.inventoryClient = inventoryClient;
        this.auditService = auditService;
    }

    @Transactional
    public PurchaseOrderResponse createPurchaseOrder(CreatePurchaseOrderRequest request) {
        String normalizedPoNumber = request.poNumber().trim().toUpperCase();
        if (purchaseOrderRepository.existsByPoNumberIgnoreCase(normalizedPoNumber)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "PO_NUMBER_EXISTS",
                    "Purchase order with number '" + normalizedPoNumber + "' already exists"
            );
        }

        Supplier supplier = supplierService.findSupplierOrThrow(request.supplierId());
        if (!supplier.isActive()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "SUPPLIER_INACTIVE",
                    "Cannot create purchase order for inactive or suspended supplier: " + supplier.getCode()
            );
        }

        String actor = currentActor();
        PurchaseOrder po = new PurchaseOrder(
                normalizedPoNumber,
                supplier,
                request.warehouseId(),
                request.expectedDeliveryDate(),
                request.currency(),
                request.notes(),
                actor
        );

        for (PurchaseOrderLineRequest lineReq : request.lines()) {
            po.addLine(new PurchaseOrderLine(
                    lineReq.sku(),
                    lineReq.productName(),
                    lineReq.orderedQty(),
                    lineReq.unitPrice()
            ));
        }

        PurchaseOrder saved = purchaseOrderRepository.save(po);
        auditService.log(
                "PO_CREATED",
                "PurchaseOrder",
                saved.getId().toString(),
                "SUCCESS",
                "Created purchase order " + saved.getPoNumber() + " for supplier " + supplier.getCode()
        );

        return PurchaseOrderResponse.from(saved);
    }

    public PurchaseOrderResponse getPurchaseOrderById(UUID id) {
        PurchaseOrder po = findDetailedOrThrow(id);
        return PurchaseOrderResponse.from(po);
    }

    public Page<PurchaseOrderResponse> listPurchaseOrders(
            PurchaseOrderStatus status,
            UUID supplierId,
            Pageable pageable
    ) {
        Page<PurchaseOrder> page;
        if (status != null) {
            page = purchaseOrderRepository.findAllByStatus(status, pageable);
        } else if (supplierId != null) {
            page = purchaseOrderRepository.findAllBySupplierId(supplierId, pageable);
        } else {
            page = purchaseOrderRepository.findAll(pageable);
        }

        return page.map(PurchaseOrderResponse::summaryFrom);
    }

    @Transactional
    public PurchaseOrderResponse updateDraftPurchaseOrder(UUID id, UpdatePurchaseOrderRequest request) {
        PurchaseOrder po = findDetailedOrThrow(id);
        try {
            po.updateDraftDetails(request.expectedDeliveryDate(), request.currency(), request.notes());
            po.clearLines();
            for (PurchaseOrderLineRequest lineReq : request.lines()) {
                po.addLine(new PurchaseOrderLine(
                        lineReq.sku(),
                        lineReq.productName(),
                        lineReq.orderedQty(),
                        lineReq.unitPrice()
                ));
            }
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_STATE", ex.getMessage());
        }

        auditService.log(
                "PO_UPDATED",
                "PurchaseOrder",
                po.getId().toString(),
                "SUCCESS",
                "Updated draft purchase order " + po.getPoNumber()
        );

        return PurchaseOrderResponse.from(po);
    }

    @Transactional
    public PurchaseOrderResponse submitPurchaseOrder(UUID id) {
        PurchaseOrder po = findDetailedOrThrow(id);
        try {
            po.submit();
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_STATE", ex.getMessage());
        }

        auditService.log(
                "PO_SUBMITTED",
                "PurchaseOrder",
                po.getId().toString(),
                "SUCCESS",
                "Submitted purchase order " + po.getPoNumber() + " for approval"
        );

        return PurchaseOrderResponse.from(po);
    }

    @Transactional
    public PurchaseOrderResponse approvePurchaseOrder(UUID id) {
        PurchaseOrder po = findDetailedOrThrow(id);
        if (!po.getSupplier().isActive()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "SUPPLIER_INACTIVE",
                    "Cannot approve purchase order because supplier '" + po.getSupplier().getCode() + "' is not active"
            );
        }

        String approver = currentActor();
        try {
            po.approve(approver);
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_STATE", ex.getMessage());
        }

        auditService.log(
                "PO_APPROVED",
                "PurchaseOrder",
                po.getId().toString(),
                "SUCCESS",
                "Approved purchase order " + po.getPoNumber()
        );

        return PurchaseOrderResponse.from(po);
    }

    @Transactional
    public PurchaseOrderResponse receivePurchaseOrder(UUID id, ReceivePurchaseOrderRequest request) {
        PurchaseOrder po = findDetailedOrThrow(id);
        if (po.getStatus() != PurchaseOrderStatus.APPROVED
                && po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_PO_STATE",
                    "Goods can only be received for APPROVED or PARTIALLY_RECEIVED orders. Current status: " + po.getStatus()
            );
        }

        Map<String, PurchaseOrderLine> linesBySku = new HashMap<>();
        for (PurchaseOrderLine line : po.getLines()) {
            linesBySku.put(line.getSku().trim().toUpperCase(), line);
        }

        Map<String, Integer> qtyBySku = new LinkedHashMap<>();
        for (ReceivePurchaseOrderRequest.ReceiveLine reqLine : request.lines()) {
            String sku = reqLine.sku().trim().toUpperCase();
            PurchaseOrderLine poLine = linesBySku.get(sku);
            if (poLine == null) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "PO_LINE_NOT_FOUND",
                        "SKU '" + sku + "' does not exist on purchase order " + po.getPoNumber()
                );
            }
            int totalQty = qtyBySku.merge(sku, reqLine.receivedQty(), Integer::sum);
            if (totalQty > poLine.getRemainingQty()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "RECEIPT_QTY_EXCEEDED",
                        "Received quantity (" + totalQty + ") exceeds remaining quantity ("
                                + poLine.getRemainingQty() + ") for SKU '" + sku + "'"
                );
            }
        }

        // Resolve all item IDs before posting any stock movements
        Map<String, UUID> itemIdsBySku = new HashMap<>();
        for (String sku : qtyBySku.keySet()) {
            itemIdsBySku.put(sku, inventoryClient.resolveItemIdBySku(sku));
        }

        String grnRef = (request.grnNumber() != null && !request.grnNumber().isBlank())
                ? request.grnNumber().trim().toUpperCase()
                : "GRN-" + po.getPoNumber() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        String reason = "GRN " + grnRef + " for PO " + po.getPoNumber();
        if (request.notes() != null && !request.notes().isBlank()) {
            reason = reason + " - " + request.notes().trim();
        }
        reason = truncate(reason, MAX_REASON_LENGTH);

        List<PostedReceipt> posted = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : qtyBySku.entrySet()) {
            String sku = entry.getKey();
            int qty = entry.getValue();
            UUID itemId = itemIdsBySku.get(sku);

            try {
                inventoryClient.recordInboundReceipt(grnRef, po.getWarehouseId(), itemId, qty, reason);
                posted.add(new PostedReceipt(sku, itemId, qty));
            } catch (RuntimeException ex) {
                if (!posted.isEmpty()) {
                    compensatePostedReceipts(po, grnRef, sku, posted, ex);
                }
                throw ex;
            }
        }

        // Apply PO line receipt updates only after all inventory movements succeed
        for (PostedReceipt receipt : posted) {
            linesBySku.get(receipt.sku()).recordReceipt(receipt.qty());
        }
        po.refreshReceiptStatus();

        auditService.log(
                "PO_RECEIVED",
                "PurchaseOrder",
                po.getId().toString(),
                "SUCCESS",
                "Received goods via " + grnRef + " for PO " + po.getPoNumber()
                        + " lines=" + qtyBySku.size()
                        + " status=" + po.getStatus()
        );

        return PurchaseOrderResponse.from(po);
    }

    @Transactional
    public PurchaseOrderResponse cancelPurchaseOrder(UUID id) {
        PurchaseOrder po = findDetailedOrThrow(id);
        try {
            po.cancel();
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_STATE", ex.getMessage());
        }

        auditService.log(
                "PO_CANCELLED",
                "PurchaseOrder",
                po.getId().toString(),
                "SUCCESS",
                "Cancelled purchase order " + po.getPoNumber()
        );

        return PurchaseOrderResponse.from(po);
    }

    private void compensatePostedReceipts(
            PurchaseOrder po,
            String grnRef,
            String failedSku,
            List<PostedReceipt> posted,
            RuntimeException originalEx
    ) {
        String revRef = buildReversalRef(grnRef);
        String revReason = truncate(
                "Auto-reversal of GRN " + grnRef + " for PO " + po.getPoNumber()
                        + " after failure on SKU " + failedSku,
                MAX_REASON_LENGTH
        );

        List<String> reversedSkus = new ArrayList<>();
        List<String> failedReversalSkus = new ArrayList<>();

        // Reverse in LIFO order so partial inventory commits are undone safely
        for (int i = posted.size() - 1; i >= 0; i--) {
            PostedReceipt prev = posted.get(i);
            try {
                inventoryClient.recordInboundReversal(
                        revRef,
                        po.getWarehouseId(),
                        prev.itemId(),
                        prev.qty(),
                        revReason
                );
                reversedSkus.add(prev.sku() + "x" + prev.qty());
                log.info("Compensated INBOUND_RECEIPT via ADJUSTMENT_OUT: grn={}, revRef={}, po={}, sku={}, qty={}",
                        grnRef, revRef, po.getPoNumber(), prev.sku(), prev.qty());
            } catch (RuntimeException revEx) {
                failedReversalSkus.add(prev.sku() + "x" + prev.qty());
                log.error("Failed to compensate INBOUND_RECEIPT: grn={}, revRef={}, po={}, sku={}, qty={}, error={}",
                        grnRef, revRef, po.getPoNumber(), prev.sku(), prev.qty(), revEx.getMessage(), revEx);
            }
        }

        String action = failedReversalSkus.isEmpty() ? "PO_RECEIVE_ROLLED_BACK" : "PO_RECEIVE_COMP_FAILED";
        String outcome = failedReversalSkus.isEmpty() ? "COMPENSATED" : "FAILED";
        String details = truncate(
                "GRN " + grnRef + " failed on SKU " + failedSku
                        + "; reversed=" + reversedSkus
                        + "; failedReversals=" + failedReversalSkus
                        + "; cause=" + originalEx.getMessage(),
                MAX_REASON_LENGTH
        );

        try {
            auditService.logInNewTransaction(action, "PurchaseOrder", po.getId().toString(), outcome, details);
        } catch (Exception auditEx) {
            log.error("Failed to persist compensation audit entry for PO {}: {}", po.getPoNumber(), auditEx.getMessage());
        }

        if (!failedReversalSkus.isEmpty()) {
            throw new ApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "PO_RECEIVE_COMPENSATION_FAILED",
                    "PO receive failed on SKU '" + failedSku + "' and auto-reversal failed for "
                            + failedReversalSkus + ". Manual inventory reconciliation required for GRN "
                            + grnRef + ". Cause: " + originalEx.getMessage()
            );
        }
    }

    private PurchaseOrder findDetailedOrThrow(UUID id) {
        return purchaseOrderRepository.findDetailedById(id)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "PURCHASE_ORDER_NOT_FOUND",
                        "Purchase order not found with id: " + id
                ));
    }

    private String currentActor() {
        return CurrentUser.get().map(CurrentUser::username).orElse("system");
    }

    private static String buildReversalRef(String grnRef) {
        String suffix = "-REV";
        String base = grnRef.length() + suffix.length() > MAX_REF_LENGTH
                ? grnRef.substring(0, MAX_REF_LENGTH - suffix.length())
                : grnRef;
        return base + suffix;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    private record PostedReceipt(String sku, UUID itemId, int qty) {
    }
}