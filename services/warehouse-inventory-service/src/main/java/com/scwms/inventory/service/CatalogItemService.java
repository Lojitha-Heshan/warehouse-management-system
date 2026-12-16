package com.scwms.inventory.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.inventory.dto.CatalogItemResponse;
import com.scwms.inventory.dto.CreateCatalogItemRequest;
import com.scwms.inventory.dto.UpdateCatalogItemRequest;
import com.scwms.inventory.entity.CatalogItem;
import com.scwms.inventory.repository.CatalogItemRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CatalogItemService {

    private final CatalogItemRepository catalogItemRepository;
    private final AuditService auditService;

    public CatalogItemService(CatalogItemRepository catalogItemRepository, AuditService auditService) {
        this.catalogItemRepository = catalogItemRepository;
        this.auditService = auditService;
    }

    @Transactional
    public CatalogItemResponse create(CreateCatalogItemRequest req) {
        String sku = req.sku().trim().toUpperCase();
        if (catalogItemRepository.existsBySkuIgnoreCase(sku)) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU_ALREADY_EXISTS",
                    "Catalog item with SKU '" + sku + "' already exists");
        }

        CatalogItem item = new CatalogItem(
                sku,
                req.name().trim(),
                req.description(),
                req.category(),
                req.unitOfMeasure(),
                req.reorderLevel(),
                req.unitCost()
        );
        CatalogItem saved = catalogItemRepository.save(item);

        auditService.log(
                "CREATE_CATALOG_ITEM",
                "CATALOG_ITEM",
                saved.getId().toString(),
                "SUCCESS",
                "Created SKU " + saved.getSku() + " (" + saved.getName() + ")"
        );
        return CatalogItemResponse.from(saved);
    }

    @Transactional
    public CatalogItemResponse update(UUID id, UpdateCatalogItemRequest req) {
        CatalogItem item = catalogItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND",
                        "Catalog item not found: " + id));

        item.update(
                req.name().trim(),
                req.description(),
                req.category(),
                req.unitOfMeasure(),
                req.reorderLevel(),
                req.unitCost(),
                req.active()
        );
        CatalogItem saved = catalogItemRepository.save(item);

        auditService.log(
                "UPDATE_CATALOG_ITEM",
                "CATALOG_ITEM",
                saved.getId().toString(),
                "SUCCESS",
                "Updated SKU " + saved.getSku() + " active=" + saved.isActive()
        );
        return CatalogItemResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CatalogItemResponse getById(UUID id) {
        CatalogItem item = catalogItemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND",
                        "Catalog item not found: " + id));
        return CatalogItemResponse.from(item);
    }

    @Transactional(readOnly = true)
    public PageResponse<CatalogItemResponse> list(boolean activeOnly, Pageable pageable) {
        Page<CatalogItem> page = activeOnly
                ? catalogItemRepository.findByActiveTrue(pageable)
                : catalogItemRepository.findAll(pageable);
        return PageResponse.from(page.map(CatalogItemResponse::from));
    }
}