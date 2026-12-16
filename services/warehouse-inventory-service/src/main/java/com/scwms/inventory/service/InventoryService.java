package com.scwms.inventory.service;

import com.scwms.common.CurrentUser;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.inventory.domain.WarehouseStatus;
import com.scwms.inventory.dto.RecordStockMovementRequest;
import com.scwms.inventory.dto.StockBalanceResponse;
import com.scwms.inventory.dto.StockMovementResponse;
import com.scwms.inventory.entity.CatalogItem;
import com.scwms.inventory.entity.StockBalance;
import com.scwms.inventory.entity.StockMovement;
import com.scwms.inventory.entity.Warehouse;
import com.scwms.inventory.repository.CatalogItemRepository;
import com.scwms.inventory.repository.StockBalanceRepository;
import com.scwms.inventory.repository.StockMovementRepository;
import com.scwms.inventory.repository.WarehouseRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class InventoryService {

    private final StockBalanceRepository stockBalanceRepository;
    private final StockMovementRepository stockMovementRepository;
    private final WarehouseRepository warehouseRepository;
    private final CatalogItemRepository catalogItemRepository;
    private final AuditService auditService;

    public InventoryService(
            StockBalanceRepository stockBalanceRepository,
            StockMovementRepository stockMovementRepository,
            WarehouseRepository warehouseRepository,
            CatalogItemRepository catalogItemRepository,
            AuditService auditService
    ) {
        this.stockBalanceRepository = stockBalanceRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.warehouseRepository = warehouseRepository;
        this.catalogItemRepository = catalogItemRepository;
        this.auditService = auditService;
    }

    @Transactional
    public StockMovementResponse recordMovement(RecordStockMovementRequest req) {
        Warehouse warehouse = warehouseRepository.findById(req.warehouseId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                        "Warehouse not found: " + req.warehouseId()));

        if (warehouse.getStatus() != WarehouseStatus.ACTIVE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WAREHOUSE_NOT_ACTIVE",
                    "Cannot record stock movement for non-active warehouse: " + warehouse.getCode());
        }

        CatalogItem item = catalogItemRepository.findById(req.itemId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND",
                        "Catalog item not found: " + req.itemId()));

        if (!item.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ITEM_INACTIVE",
                    "Cannot record stock movement for inactive SKU: " + item.getSku());
        }

        StockBalance balance = stockBalanceRepository
                .findByWarehouseIdAndItemId(warehouse.getId(), item.getId())
                .orElseGet(() -> new StockBalance(warehouse, item));

        int qty = req.quantity();
        switch (req.movementType()) {
            case INBOUND_RECEIPT, ADJUSTMENT_IN -> balance.receive(qty);
            case OUTBOUND_DISPATCH -> balance.dispatch(qty, Boolean.TRUE.equals(req.fromReserved()));
            case RESERVE -> balance.reserve(qty);
            case RELEASE_RESERVATION -> balance.releaseReservation(qty);
            case ADJUSTMENT_OUT -> balance.adjustOut(qty);
        }

        StockBalance savedBalance = stockBalanceRepository.save(balance);
        String actor = CurrentUser.get().map(CurrentUser::username).orElse("system");

        StockMovement movement = new StockMovement(
                req.referenceNumber().trim(),
                warehouse,
                item,
                req.movementType(),
                qty,
                savedBalance.getOnHandQty(),
                req.reason(),
                actor
        );
        StockMovement savedMovement = stockMovementRepository.save(movement);

        auditService.log(
                "STOCK_" + req.movementType().name(),
                "STOCK_BALANCE",
                savedBalance.getId().toString(),
                "SUCCESS",
                String.format("%s qty=%d sku=%s wh=%s ref=%s onHand=%d reserved=%d",
                        req.movementType(), qty, item.getSku(), warehouse.getCode(),
                        req.referenceNumber().trim(), savedBalance.getOnHandQty(), savedBalance.getReservedQty())
        );

        return StockMovementResponse.from(savedMovement);
    }

    @Transactional(readOnly = true)
    public PageResponse<StockBalanceResponse> getBalances(UUID warehouseId, Pageable pageable) {
        Page<StockBalance> page = (warehouseId != null)
                ? stockBalanceRepository.findByWarehouseId(warehouseId, pageable)
                : stockBalanceRepository.findAll(pageable);
        return PageResponse.from(page.map(StockBalanceResponse::from));
    }

    @Transactional(readOnly = true)
    public StockBalanceResponse getBalance(UUID warehouseId, UUID itemId) {
        StockBalance balance = stockBalanceRepository.findByWarehouseIdAndItemId(warehouseId, itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STOCK_BALANCE_NOT_FOUND",
                        "No stock record found for warehouse " + warehouseId + " and item " + itemId));
        return StockBalanceResponse.from(balance);
    }

    @Transactional(readOnly = true)
    public List<StockBalanceResponse> getLowStockAlerts() {
        return stockBalanceRepository.findLowStockItems().stream()
                .map(StockBalanceResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<StockMovementResponse> getMovements(UUID warehouseId, Pageable pageable) {
        Page<StockMovement> page = (warehouseId != null)
                ? stockMovementRepository.findByWarehouseIdOrderByOccurredAtDesc(warehouseId, pageable)
                : stockMovementRepository.findAllByOrderByOccurredAtDesc(pageable);
        return PageResponse.from(page.map(StockMovementResponse::from));
    }
}