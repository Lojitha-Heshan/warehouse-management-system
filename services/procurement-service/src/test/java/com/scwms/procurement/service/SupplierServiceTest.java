package com.scwms.procurement.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.procurement.domain.Supplier;
import com.scwms.procurement.domain.SupplierStatus;
import com.scwms.procurement.dto.CreateSupplierRequest;
import com.scwms.procurement.dto.SupplierResponse;
import com.scwms.procurement.dto.UpdateSupplierRequest;
import com.scwms.procurement.repository.SupplierRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private SupplierService supplierService;

    private Supplier supplierWithId(UUID id, String code, String name) {
        Supplier supplier = new Supplier(code, name, "ops@acme.test", "+94112223333", "Colombo");
        ReflectionTestUtils.setField(supplier, "id", id);
        return supplier;
    }

    @Test
    void createSupplier_normalizesFieldsSavesAndAudits() {
        UUID assignedId = UUID.randomUUID();
        when(supplierRepository.existsByCodeIgnoreCase("SUP-LK")).thenReturn(false);
        when(supplierRepository.save(any(Supplier.class))).thenAnswer(inv -> {
            Supplier s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", assignedId);
            return s;
        });

        SupplierResponse response = supplierService.createSupplier(new CreateSupplierRequest(
                "  sup-lk  ", "  Lanka Hardware  ", "  SALES@LANKA.TEST  ", "  +9477123  ", "  Kandy  "
        ));

        assertEquals(assignedId, response.id());
        assertEquals("SUP-LK", response.code());
        assertEquals("Lanka Hardware", response.name());
        assertEquals("sales@lanka.test", response.contactEmail());
        assertEquals("+9477123", response.phone());
        assertEquals("Kandy", response.address());
        assertEquals(SupplierStatus.ACTIVE, response.status());
        verify(auditService).log(
                eq("SUPPLIER_CREATED"),
                eq("Supplier"),
                eq(assignedId.toString()),
                eq("SUCCESS"),
                contains("SUP-LK (Lanka Hardware)")
        );
    }

    @Test
    void createSupplier_duplicateCode_throwsConflictWithoutSaveOrAudit() {
        when(supplierRepository.existsByCodeIgnoreCase("SUP-DUP")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> supplierService.createSupplier(
                new CreateSupplierRequest("sup-dup", "Dup", "a@b.test", null, null)
        ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SUPPLIER_CODE_EXISTS", ex.getCode());
        verify(supplierRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void getSupplierById_returnsFoundOrThrowsNotFound() {
        UUID id = UUID.randomUUID();
        Supplier supplier = supplierWithId(id, "SUP-01", "Acme");
        when(supplierRepository.findById(id)).thenReturn(Optional.of(supplier));

        SupplierResponse found = supplierService.getSupplierById(id);
        assertEquals(id, found.id());
        assertEquals("SUP-01", found.code());

        UUID missing = UUID.randomUUID();
        when(supplierRepository.findById(missing)).thenReturn(Optional.empty());
        ApiException ex = assertThrows(ApiException.class, () -> supplierService.getSupplierById(missing));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("SUPPLIER_NOT_FOUND", ex.getCode());
    }

    @Test
    void listSuppliers_delegatesByStatusPresence() {
        Pageable pageable = PageRequest.of(0, 20);
        Supplier supplier = supplierWithId(UUID.randomUUID(), "SUP-01", "Acme");
        Page<Supplier> page = new PageImpl<>(List.of(supplier), pageable, 1);

        when(supplierRepository.findAllByStatus(SupplierStatus.ACTIVE, pageable)).thenReturn(page);
        when(supplierRepository.findAll(pageable)).thenReturn(page);

        Page<SupplierResponse> filtered = supplierService.listSuppliers(SupplierStatus.ACTIVE, pageable);
        Page<SupplierResponse> all = supplierService.listSuppliers(null, pageable);

        assertEquals(1, filtered.getTotalElements());
        assertEquals("SUP-01", filtered.getContent().get(0).code());
        assertEquals(1, all.getTotalElements());
        verify(supplierRepository).findAllByStatus(SupplierStatus.ACTIVE, pageable);
        verify(supplierRepository).findAll(pageable);
    }

    @Test
    void updateSupplier_updatesDetailsAndAudits() {
        UUID id = UUID.randomUUID();
        Supplier supplier = supplierWithId(id, "SUP-02", "Old Name");
        when(supplierRepository.findById(id)).thenReturn(Optional.of(supplier));

        SupplierResponse updated = supplierService.updateSupplier(
                id,
                new UpdateSupplierRequest("  New Name  ", "  INFO@NEW.TEST  ", null, null)
        );

        assertEquals("New Name", updated.name());
        assertEquals("info@new.test", updated.contactEmail());
        assertNull(updated.phone());
        assertNull(updated.address());
        verify(auditService).log(
                eq("SUPPLIER_UPDATED"),
                eq("Supplier"),
                eq(id.toString()),
                eq("SUCCESS"),
                contains("SUP-02")
        );
    }

    @Test
    void changeSupplierStatus_skipsAuditWhenUnchangedAndAuditsOnTransition() {
        UUID id = UUID.randomUUID();
        Supplier supplier = supplierWithId(id, "SUP-03", "Metro");
        when(supplierRepository.findById(id)).thenReturn(Optional.of(supplier));

        SupplierResponse unchanged = supplierService.changeSupplierStatus(id, SupplierStatus.ACTIVE);
        assertEquals(SupplierStatus.ACTIVE, unchanged.status());
        verifyNoInteractions(auditService);

        SupplierResponse suspended = supplierService.changeSupplierStatus(id, SupplierStatus.SUSPENDED);
        assertEquals(SupplierStatus.SUSPENDED, suspended.status());
        verify(auditService).log(
                eq("SUPPLIER_STATUS_CHANGED"),
                eq("Supplier"),
                eq(id.toString()),
                eq("SUCCESS"),
                contains("from ACTIVE to SUSPENDED")
        );
    }
}
