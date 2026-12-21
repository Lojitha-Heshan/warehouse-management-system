package com.scwms.inventory.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.inventory.domain.MovementType;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private StockBalanceRepository stockBalanceRepository;

    @Mock
    private StockMovementRepository stockMovementRepository;

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private CatalogItemRepository catalogItemRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private InventoryService inventoryService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username) {
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject("sub-1")
                .claim("preferred_username", username)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    @Test
    void recordMovement_inboundReceiptWhenNoExistingBalance_createsBalanceRecordsActorAndAudits() {
        authenticateAs("heshan");
        Warehouse wh = new Warehouse("WH-01", "Main", "Colombo", 1000);
        CatalogItem item = new CatalogItem("SKU-01", "Widget", null, "Cat", "UNIT", 5, BigDecimal.TEN);
        when(warehouseRepository.findById(wh.getId())).thenReturn(Optional.of(wh));
        when(catalogItemRepository.findById(item.getId())).thenReturn(Optional.of(item));
        when(stockBalanceRepository.findByWarehouseIdAndItemId(wh.getId(), item.getId())).thenReturn(Optional.empty());
        when(stockBalanceRepository.save(any(StockBalance.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(inv -> inv.getArgument(0));

        StockMovementResponse response = inventoryService.recordMovement(new RecordStockMovementRequest(
                "  PO-100  ", wh.getId(), item.getId(), MovementType.INBOUND_RECEIPT, 15, null, "Initial receipt"
        ));

        assertEquals("PO-100", response.referenceNumber());
        assertEquals(MovementType.INBOUND_RECEIPT, response.movementType());
        assertEquals(15, response.quantity());
        assertEquals(15, response.balanceAfter());
        assertEquals("heshan", response.performedBy());
        verify(auditService).log(
                eq("STOCK_INBOUND_RECEIPT"),
                eq("STOCK_BALANCE"),
                any(String.class),
                eq("SUCCESS"),
                contains("onHand=15 reserved=0")
        );
    }

    @Test
    void recordMovement_allMovementTypes_applyExpectedTransitionsAndFallbackSystemActor() {
        Warehouse wh = new Warehouse("WH-01", "Main", "Colombo", 1000);
        CatalogItem item = new CatalogItem("SKU-01", "Widget", null, "Cat", "UNIT", 5, BigDecimal.TEN);
        StockBalance balance = new StockBalance(wh, item);
        balance.receive(10);

        when(warehouseRepository.findById(wh.getId())).thenReturn(Optional.of(wh));
        when(catalogItemRepository.findById(item.getId())).thenReturn(Optional.of(item));
        when(stockBalanceRepository.findByWarehouseIdAndItemId(wh.getId(), item.getId())).thenReturn(Optional.of(balance));
        when(stockBalanceRepository.save(any(StockBalance.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(inv -> inv.getArgument(0));

        StockMovementResponse adjIn = inventoryService.recordMovement(new RecordStockMovementRequest(
                "REF-1", wh.getId(), item.getId(), MovementType.ADJUSTMENT_IN, 5, null, "Cycle count"
        ));
        assertEquals(15, adjIn.balanceAfter());
        assertEquals("system", adjIn.performedBy());

        StockMovementResponse reserved = inventoryService.recordMovement(new RecordStockMovementRequest(
                "REF-2", wh.getId(), item.getId(), MovementType.RESERVE, 6, null, "Order hold"
        ));
        assertEquals(15, reserved.balanceAfter());
        assertEquals(6, balance.getReservedQty());

        StockMovementResponse dispatchReserved = inventoryService.recordMovement(new RecordStockMovementRequest(
                "REF-3", wh.getId(), item.getId(), MovementType.OUTBOUND_DISPATCH, 4, true, "Ship order"
        ));
        assertEquals(11, dispatchReserved.balanceAfter());
        assertEquals(2, balance.getReservedQty());

        StockMovementResponse dispatchFree = inventoryService.recordMovement(new RecordStockMovementRequest(
                "REF-4", wh.getId(), item.getId(), MovementType.OUTBOUND_DISPATCH, 3, null, "Walk-in"
        ));
        assertEquals(8, dispatchFree.balanceAfter());
        assertEquals(2, balance.getReservedQty());

        StockMovementResponse released = inventoryService.recordMovement(new RecordStockMovementRequest(
                "REF-5", wh.getId(), item.getId(), MovementType.RELEASE_RESERVATION, 1, null, "Cancel partial"
        ));
        assertEquals(8, released.balanceAfter());
        assertEquals(1, balance.getReservedQty());

        StockMovementResponse adjOut = inventoryService.recordMovement(new RecordStockMovementRequest(
                "REF-6", wh.getId(), item.getId(), MovementType.ADJUSTMENT_OUT, 2, null, "Damaged"
        ));
        assertEquals(6, adjOut.balanceAfter());
        assertEquals(1, balance.getReservedQty());
        assertEquals(5, balance.getAvailableQty());
    }

    @Test
    void recordMovement_guardChecks_throwExpectedApiExceptions() {
        UUID whId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        RecordStockMovementRequest req = new RecordStockMovementRequest(
                "REF", whId, itemId, MovementType.INBOUND_RECEIPT, 5, null, null
        );

        when(warehouseRepository.findById(whId)).thenReturn(Optional.empty());
        ApiException whMissing = assertThrows(ApiException.class, () -> inventoryService.recordMovement(req));
        assertEquals(HttpStatus.NOT_FOUND, whMissing.getStatus());
        assertEquals("WAREHOUSE_NOT_FOUND", whMissing.getCode());

        Warehouse inactiveWh = new Warehouse("WH-OFF", "Closed", "Galle", 100);
        inactiveWh.update("Closed", "Galle", 100, WarehouseStatus.INACTIVE);
        when(warehouseRepository.findById(whId)).thenReturn(Optional.of(inactiveWh));
        ApiException whInactive = assertThrows(ApiException.class, () -> inventoryService.recordMovement(req));
        assertEquals(HttpStatus.BAD_REQUEST, whInactive.getStatus());
        assertEquals("WAREHOUSE_NOT_ACTIVE", whInactive.getCode());

        Warehouse activeWh = new Warehouse("WH-ON", "Open", "Colombo", 100);
        when(warehouseRepository.findById(whId)).thenReturn(Optional.of(activeWh));
        when(catalogItemRepository.findById(itemId)).thenReturn(Optional.empty());
        ApiException itemMissing = assertThrows(ApiException.class, () -> inventoryService.recordMovement(req));
        assertEquals(HttpStatus.NOT_FOUND, itemMissing.getStatus());
        assertEquals("ITEM_NOT_FOUND", itemMissing.getCode());

        CatalogItem inactiveItem = new CatalogItem("SKU-OFF", "Old", null, "Cat", "UNIT", 5, BigDecimal.ONE);
        inactiveItem.update("Old", null, "Cat", "UNIT", 5, BigDecimal.ONE, false);
        when(catalogItemRepository.findById(itemId)).thenReturn(Optional.of(inactiveItem));
        ApiException itemInactive = assertThrows(ApiException.class, () -> inventoryService.recordMovement(req));
        assertEquals(HttpStatus.BAD_REQUEST, itemInactive.getStatus());
        assertEquals("ITEM_INACTIVE", itemInactive.getCode());

        verifyNoInteractions(stockBalanceRepository, stockMovementRepository, auditService);
    }

    @Test
    void getBalance_mapsLowStockBoundaryAndThrowsWhenMissing() {
        Warehouse wh = new Warehouse("WH-01", "Main", "Colombo", 100);
        CatalogItem item = new CatalogItem("SKU-01", "Widget", null, "Cat", "UNIT", 10, BigDecimal.ONE);
        StockBalance atBoundary = new StockBalance(wh, item);
        atBoundary.receive(12);
        atBoundary.reserve(2);

        when(stockBalanceRepository.findByWarehouseIdAndItemId(wh.getId(), item.getId()))
                .thenReturn(Optional.of(atBoundary));
        StockBalanceResponse low = inventoryService.getBalance(wh.getId(), item.getId());
        assertEquals(10, low.availableQty());
        assertTrue(low.lowStock());

        atBoundary.releaseReservation(1);
        StockBalanceResponse healthy = inventoryService.getBalance(wh.getId(), item.getId());
        assertEquals(11, healthy.availableQty());
        assertFalse(healthy.lowStock());

        UUID missingItem = UUID.randomUUID();
        when(stockBalanceRepository.findByWarehouseIdAndItemId(wh.getId(), missingItem))
                .thenReturn(Optional.empty());
        ApiException ex = assertThrows(ApiException.class, () -> inventoryService.getBalance(wh.getId(), missingItem));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("STOCK_BALANCE_NOT_FOUND", ex.getCode());
    }

    @Test
    void getLowStockAlerts_getBalances_andGetMovements_delegateProperly() {
        Warehouse wh = new Warehouse("WH-01", "Main", "Colombo", 100);
        CatalogItem item = new CatalogItem("SKU-01", "Widget", null, "Cat", "UNIT", 5, BigDecimal.ONE);
        StockBalance balance = new StockBalance(wh, item);
        balance.receive(3);
        StockMovement movement = new StockMovement("REF-1", wh, item, MovementType.INBOUND_RECEIPT, 3, 3, "ok", "system");
        Pageable pageable = PageRequest.of(0, 10);

        when(stockBalanceRepository.findLowStockItems()).thenReturn(List.of(balance));
        List<StockBalanceResponse> alerts = inventoryService.getLowStockAlerts();
        assertEquals(1, alerts.size());
        assertTrue(alerts.get(0).lowStock());

        Page<StockBalance> balPage = new PageImpl<>(List.of(balance), pageable, 1);
        when(stockBalanceRepository.findByWarehouseId(wh.getId(), pageable)).thenReturn(balPage);
        when(stockBalanceRepository.findAll(pageable)).thenReturn(balPage);
        PageResponse<StockBalanceResponse> filteredBal = inventoryService.getBalances(wh.getId(), pageable);
        PageResponse<StockBalanceResponse> allBal = inventoryService.getBalances(null, pageable);
        assertNotNull(filteredBal);
        assertNotNull(allBal);
        verify(stockBalanceRepository).findByWarehouseId(wh.getId(), pageable);
        verify(stockBalanceRepository).findAll(pageable);

        Page<StockMovement> movPage = new PageImpl<>(List.of(movement), pageable, 1);
        when(stockMovementRepository.findByWarehouseIdOrderByOccurredAtDesc(wh.getId(), pageable)).thenReturn(movPage);
        when(stockMovementRepository.findAllByOrderByOccurredAtDesc(pageable)).thenReturn(movPage);
        PageResponse<StockMovementResponse> filteredMov = inventoryService.getMovements(wh.getId(), pageable);
        PageResponse<StockMovementResponse> allMov = inventoryService.getMovements(null, pageable);
        assertNotNull(filteredMov);
        assertNotNull(allMov);
        verify(stockMovementRepository).findByWarehouseIdOrderByOccurredAtDesc(wh.getId(), pageable);
        verify(stockMovementRepository).findAllByOrderByOccurredAtDesc(pageable);
    }
}
