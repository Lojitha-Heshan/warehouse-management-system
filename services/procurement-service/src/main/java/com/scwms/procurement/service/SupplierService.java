package com.scwms.procurement.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.procurement.domain.Supplier;
import com.scwms.procurement.domain.SupplierStatus;
import com.scwms.procurement.dto.CreateSupplierRequest;
import com.scwms.procurement.dto.SupplierResponse;
import com.scwms.procurement.dto.UpdateSupplierRequest;
import com.scwms.procurement.repository.SupplierRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final AuditService auditService;

    public SupplierService(SupplierRepository supplierRepository, AuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    @Transactional
    public SupplierResponse createSupplier(CreateSupplierRequest request) {
        String normalizedCode = request.code().trim().toUpperCase();
        if (supplierRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "SUPPLIER_CODE_EXISTS",
                    "Supplier with code '" + normalizedCode + "' already exists"
            );
        }

        Supplier supplier = new Supplier(
                normalizedCode,
                request.name(),
                request.contactEmail(),
                request.phone(),
                request.address()
        );

        Supplier saved = supplierRepository.save(supplier);
        auditService.log(
                "SUPPLIER_CREATED",
                "Supplier",
                saved.getId().toString(),
                "SUCCESS",
                "Created supplier " + saved.getCode() + " (" + saved.getName() + ")"
        );

        return SupplierResponse.from(saved);
    }

    public SupplierResponse getSupplierById(UUID id) {
        Supplier supplier = findSupplierOrThrow(id);
        return SupplierResponse.from(supplier);
    }

    public Page<SupplierResponse> listSuppliers(SupplierStatus status, Pageable pageable) {
        Page<Supplier> page = (status != null)
                ? supplierRepository.findAllByStatus(status, pageable)
                : supplierRepository.findAll(pageable);

        return page.map(SupplierResponse::from);
    }

    @Transactional
    public SupplierResponse updateSupplier(UUID id, UpdateSupplierRequest request) {
        Supplier supplier = findSupplierOrThrow(id);
        supplier.updateDetails(
                request.name(),
                request.contactEmail(),
                request.phone(),
                request.address()
        );

        auditService.log(
                "SUPPLIER_UPDATED",
                "Supplier",
                supplier.getId().toString(),
                "SUCCESS",
                "Updated details for supplier " + supplier.getCode()
        );

        return SupplierResponse.from(supplier);
    }

    @Transactional
    public SupplierResponse changeSupplierStatus(UUID id, SupplierStatus newStatus) {
        Supplier supplier = findSupplierOrThrow(id);
        SupplierStatus previousStatus = supplier.getStatus();

        if (previousStatus == newStatus) {
            return SupplierResponse.from(supplier);
        }

        supplier.changeStatus(newStatus);
        auditService.log(
                "SUPPLIER_STATUS_CHANGED",
                "Supplier",
                supplier.getId().toString(),
                "SUCCESS",
                "Changed status of supplier " + supplier.getCode() + " from " + previousStatus + " to " + newStatus
        );

        return SupplierResponse.from(supplier);
    }

    public Supplier findSupplierOrThrow(UUID id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "SUPPLIER_NOT_FOUND",
                        "Supplier not found with id: " + id
                ));
    }
}