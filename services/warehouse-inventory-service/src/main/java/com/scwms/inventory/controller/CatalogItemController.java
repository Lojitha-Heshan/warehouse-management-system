package com.scwms.inventory.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.inventory.dto.CatalogItemResponse;
import com.scwms.inventory.dto.CreateCatalogItemRequest;
import com.scwms.inventory.dto.UpdateCatalogItemRequest;
import com.scwms.inventory.service.CatalogItemService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/items")
public class CatalogItemController {

    private final CatalogItemService catalogItemService;

    public CatalogItemController(CatalogItemService catalogItemService) {
        this.catalogItemService = catalogItemService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public CatalogItemResponse create(@Valid @RequestBody CreateCatalogItemRequest request) {
        return catalogItemService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public CatalogItemResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateCatalogItemRequest request) {
        return catalogItemService.update(id, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public CatalogItemResponse getById(@PathVariable UUID id) {
        return catalogItemService.getById(id);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<CatalogItemResponse> list(
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @PageableDefault(size = 20, sort = "sku") Pageable pageable
    ) {
        return catalogItemService.list(activeOnly, pageable);
    }
}