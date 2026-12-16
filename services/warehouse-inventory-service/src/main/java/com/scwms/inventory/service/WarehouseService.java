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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final AuditService auditService;

    public WarehouseService(WarehouseRepository warehouseRepository, AuditService auditService) {
        this.warehouseRepository = warehouseRepository;
        this.auditService = auditService;
    }

    @Transactional
    public WarehouseResponse create(CreateWarehouseRequest req) {
        String code = req.code().trim().toUpperCase();
        if (warehouseRepository.existsByCodeIgnoreCase(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "WAREHOUSE_CODE_EXISTS",
                    "Warehouse with code '" + code + "' already exists");
        }

        Warehouse warehouse = new Warehouse(code, req.name().trim(), req.location().trim(), req.capacityUnits());
        Warehouse saved = warehouseRepository.save(warehouse);

        auditService.log(
                "CREATE_WAREHOUSE",
                "WAREHOUSE",
                saved.getId().toString(),
                "SUCCESS",
                "Created warehouse " + saved.getCode() + " (" + saved.getName() + ")"
        );
        return WarehouseResponse.from(saved);
    }

    @Transactional
    public WarehouseResponse update(UUID id, UpdateWarehouseRequest req) {
        Warehouse warehouse = warehouseRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                        "Warehouse not found: " + id));

        warehouse.update(req.name().trim(), req.location().trim(), req.capacityUnits(), req.status());
        Warehouse saved = warehouseRepository.save(warehouse);

        auditService.log(
                "UPDATE_WAREHOUSE",
                "WAREHOUSE",
                saved.getId().toString(),
                "SUCCESS",
                "Updated warehouse " + saved.getCode() + " status=" + saved.getStatus()
        );
        return WarehouseResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getById(UUID id) {
        Warehouse warehouse = warehouseRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND",
                        "Warehouse not found: " + id));
        return WarehouseResponse.from(warehouse);
    }

    @Transactional(readOnly = true)
    public PageResponse<WarehouseResponse> list(WarehouseStatus status, Pageable pageable) {
        Page<Warehouse> page = (status != null)
                ? warehouseRepository.findByStatus(status, pageable)
                : warehouseRepository.findAll(pageable);
        return PageResponse.from(page.map(WarehouseResponse::from));
    }
}