package com.scwms.inventory.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.inventory.dto.CatalogItemResponse;
import com.scwms.inventory.dto.CreateCatalogItemRequest;
import com.scwms.inventory.dto.UpdateCatalogItemRequest;
import com.scwms.inventory.entity.CatalogItem;
import com.scwms.inventory.repository.CatalogItemRepository;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogItemServiceTest {

    @Mock
    private CatalogItemRepository catalogItemRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private CatalogItemService catalogItemService;

    @Test
    void create_normalizesSkuAppliesDefaultsSavesAndAudits() {
        when(catalogItemRepository.existsBySkuIgnoreCase("SKU-100")).thenReturn(false);
        when(catalogItemRepository.save(any(CatalogItem.class))).thenAnswer(inv -> inv.getArgument(0));

        CatalogItemResponse response = catalogItemService.create(
                new CreateCatalogItemRequest("  sku-100  ", "  Steel Bolt  ", "M8 bolt", "Hardware", "   ", null, null)
        );

        assertEquals("SKU-100", response.sku());
        assertEquals("Steel Bolt", response.name());
        assertEquals("UNIT", response.unitOfMeasure());
        assertEquals(10, response.reorderLevel());
        assertEquals(BigDecimal.ZERO, response.unitCost());
        assertTrue(response.active());
        verify(auditService).log(
                eq("CREATE_CATALOG_ITEM"),
                eq("CATALOG_ITEM"),
                eq(response.id().toString()),
                eq("SUCCESS"),
                contains("SKU-100")
        );
    }

    @Test
    void create_duplicateSku_throwsConflictWithoutSaveOrAudit() {
        when(catalogItemRepository.existsBySkuIgnoreCase("SKU-DUP")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> catalogItemService.create(
                new CreateCatalogItemRequest("sku-dup", "Dup", null, "Cat", "BOX", 5, BigDecimal.ONE)
        ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SKU_ALREADY_EXISTS", ex.getCode());
        verify(catalogItemRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void update_preservesOptionalNullsAndDeactivatesWhenRequested() {
        CatalogItem existing = new CatalogItem("SKU-200", "Box", "Cardboard", "Pack", "BOX", 15, new BigDecimal("2.50"));
        UUID id = existing.getId();
        when(catalogItemRepository.findById(id)).thenReturn(Optional.of(existing));
        when(catalogItemRepository.save(any(CatalogItem.class))).thenAnswer(inv -> inv.getArgument(0));

        CatalogItemResponse preserved = catalogItemService.update(
                id,
                new UpdateCatalogItemRequest("  Heavy Box  ", "Reinforced", "Packaging", "  ", null, null, null)
        );
        assertEquals("Heavy Box", preserved.name());
        assertEquals("BOX", preserved.unitOfMeasure());
        assertEquals(15, preserved.reorderLevel());
        assertEquals(new BigDecimal("2.50"), preserved.unitCost());
        assertTrue(preserved.active());

        CatalogItemResponse deactivated = catalogItemService.update(
                id,
                new UpdateCatalogItemRequest("Heavy Box", "Reinforced", "Packaging", "PACK", 25, new BigDecimal("3.75"), false)
        );
        assertEquals("PACK", deactivated.unitOfMeasure());
        assertEquals(25, deactivated.reorderLevel());
        assertEquals(new BigDecimal("3.75"), deactivated.unitCost());
        assertFalse(deactivated.active());
        verify(auditService).log(
                eq("UPDATE_CATALOG_ITEM"),
                eq("CATALOG_ITEM"),
                eq(id.toString()),
                eq("SUCCESS"),
                contains("active=false")
        );
    }

    @Test
    void updateAndGetById_whenMissing_throwNotFound() {
        UUID missingId = UUID.randomUUID();
        when(catalogItemRepository.findById(missingId)).thenReturn(Optional.empty());

        ApiException updateEx = assertThrows(ApiException.class, () -> catalogItemService.update(
                missingId,
                new UpdateCatalogItemRequest("X", null, "Cat", "UNIT", 5, BigDecimal.ONE, true)
        ));
        assertEquals(HttpStatus.NOT_FOUND, updateEx.getStatus());
        assertEquals("ITEM_NOT_FOUND", updateEx.getCode());

        ApiException getEx = assertThrows(ApiException.class, () -> catalogItemService.getById(missingId));
        assertEquals(HttpStatus.NOT_FOUND, getEx.getStatus());
        assertEquals("ITEM_NOT_FOUND", getEx.getCode());
    }

    @Test
    void getById_whenPresent_returnsResponse() {
        CatalogItem item = new CatalogItem("SKU-300", "Tape", null, "Pack", "ROLL", 20, BigDecimal.TEN);
        when(catalogItemRepository.findById(item.getId())).thenReturn(Optional.of(item));

        CatalogItemResponse response = catalogItemService.getById(item.getId());

        assertEquals("SKU-300", response.sku());
        assertEquals(item.getId(), response.id());
    }

    @Test
    void list_delegatesBasedOnActiveOnlyFlag() {
        Pageable pageable = PageRequest.of(0, 20);
        CatalogItem item = new CatalogItem("SKU-1", "Item", null, "Cat", "UNIT", 5, BigDecimal.ONE);
        Page<CatalogItem> page = new PageImpl<>(List.of(item), pageable, 1);
        when(catalogItemRepository.findByActiveTrue(pageable)).thenReturn(page);
        when(catalogItemRepository.findAll(pageable)).thenReturn(page);

        PageResponse<CatalogItemResponse> active = catalogItemService.list(true, pageable);
        PageResponse<CatalogItemResponse> all = catalogItemService.list(false, pageable);

        assertNotNull(active);
        assertNotNull(all);
        verify(catalogItemRepository).findByActiveTrue(pageable);
        verify(catalogItemRepository).findAll(pageable);
    }
}
