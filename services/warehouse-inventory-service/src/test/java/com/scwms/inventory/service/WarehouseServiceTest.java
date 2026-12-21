package com.scwms.inventory.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.inventory.domain.WarehouseStatus;
import com.scwms.inventory.dto.CreateWarehouseRequest;
import com.scwms.inventory.dto.UpdateWarehouseRequest;
import com.scwms.inventory.dto.WarehouseResponse;
import com.scwms.inventory.entity.Warehouse;
import com.scwms.inventory.repository.WarehouseRepository;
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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceTest {

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private WarehouseService warehouseService;

    @Test
    void create_normalizesCodeSavesAndAudits() {
        when(warehouseRepository.existsByCodeIgnoreCase("WH-CMB")).thenReturn(false);
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(inv -> inv.getArgument(0));

        WarehouseResponse response = warehouseService.create(
                new CreateWarehouseRequest("  wh-cmb  ", "  Colombo Main  ", "  Colombo 10  ", 5000)
        );

        assertNotNull(response.id());
        assertEquals("WH-CMB", response.code());
        assertEquals("Colombo Main", response.name());
        assertEquals("Colombo 10", response.location());
        assertEquals(5000, response.capacityUnits());
        assertEquals(WarehouseStatus.ACTIVE, response.status());
        verify(auditService).log(
                eq("CREATE_WAREHOUSE"),
                eq("WAREHOUSE"),
                eq(response.id().toString()),
                eq("SUCCESS"),
                contains("WH-CMB")
        );
    }

    @Test
    void create_duplicateCode_throwsConflictWithoutSaveOrAudit() {
        when(warehouseRepository.existsByCodeIgnoreCase("WH-DUP")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> warehouseService.create(
                new CreateWarehouseRequest("wh-dup", "Dup", "Kandy", 100)
        ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("WAREHOUSE_CODE_EXISTS", ex.getCode());
        verify(warehouseRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void update_preservesStatusWhenNullAndAppliesExplicitStatus() {
        Warehouse existing = new Warehouse("WH-01", "Old Name", "Old Loc", 100);
        UUID id = existing.getId();
        when(warehouseRepository.findById(id)).thenReturn(Optional.of(existing));
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(inv -> inv.getArgument(0));

        WarehouseResponse unchangedStatus = warehouseService.update(
                id,
                new UpdateWarehouseRequest("  New Name ", " New Loc ", 250, null)
        );
        assertEquals("New Name", unchangedStatus.name());
        assertEquals("New Loc", unchangedStatus.location());
        assertEquals(250, unchangedStatus.capacityUnits());
        assertEquals(WarehouseStatus.ACTIVE, unchangedStatus.status());

        WarehouseResponse maintenance = warehouseService.update(
                id,
                new UpdateWarehouseRequest("Maint Name", "Maint Loc", 300, WarehouseStatus.MAINTENANCE)
        );
        assertEquals(WarehouseStatus.MAINTENANCE, maintenance.status());
        verify(auditService).log(
                eq("UPDATE_WAREHOUSE"),
                eq("WAREHOUSE"),
                eq(id.toString()),
                eq("SUCCESS"),
                contains("status=MAINTENANCE")
        );
    }

    @Test
    void updateAndGetById_whenMissing_throwNotFound() {
        UUID missingId = UUID.randomUUID();
        when(warehouseRepository.findById(missingId)).thenReturn(Optional.empty());

        ApiException updateEx = assertThrows(ApiException.class, () -> warehouseService.update(
                missingId,
                new UpdateWarehouseRequest("Name", "Loc", 10, WarehouseStatus.INACTIVE)
        ));
        assertEquals(HttpStatus.NOT_FOUND, updateEx.getStatus());
        assertEquals("WAREHOUSE_NOT_FOUND", updateEx.getCode());

        ApiException getEx = assertThrows(ApiException.class, () -> warehouseService.getById(missingId));
        assertEquals(HttpStatus.NOT_FOUND, getEx.getStatus());
        assertEquals("WAREHOUSE_NOT_FOUND", getEx.getCode());
    }

    @Test
    void getById_whenPresent_returnsResponse() {
        Warehouse existing = new Warehouse("WH-02", "Galle Depot", "Galle", 800);
        when(warehouseRepository.findById(existing.getId())).thenReturn(Optional.of(existing));

        WarehouseResponse response = warehouseService.getById(existing.getId());

        assertEquals(existing.getId(), response.id());
        assertEquals("WH-02", response.code());
    }

    @Test
    void list_delegatesByStatusPresence() {
        Pageable pageable = PageRequest.of(0, 10);
        Warehouse wh = new Warehouse("WH-01", "Hub", "Colombo", 500);
        Page<Warehouse> page = new PageImpl<>(List.of(wh), pageable, 1);
        when(warehouseRepository.findByStatus(WarehouseStatus.ACTIVE, pageable)).thenReturn(page);
        when(warehouseRepository.findAll(pageable)).thenReturn(page);

        PageResponse<WarehouseResponse> filtered = warehouseService.list(WarehouseStatus.ACTIVE, pageable);
        PageResponse<WarehouseResponse> all = warehouseService.list(null, pageable);

        assertNotNull(filtered);
        assertNotNull(all);
        verify(warehouseRepository).findByStatus(WarehouseStatus.ACTIVE, pageable);
        verify(warehouseRepository).findAll(pageable);
    }
}
