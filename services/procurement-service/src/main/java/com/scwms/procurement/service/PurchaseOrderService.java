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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class PurchaseOrderService {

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
        if (reason.length() > 500) {
            reason = reason.substring(0, 500);
        }

        for (Map.Entry<String, Integer> entry : qtyBySku.entrySet()) {
            String sku = entry.getKey();
            int qty = entry.getValue();
            inventoryClient.recordInboundReceipt(
                    grnRef,
                    po.getWarehouseId(),
                    itemIdsBySku.get(sku),
                    qty,
                    reason
            );
            linesBySku.get(sku).recordReceipt(qty);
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
}