package com.scwms.analytics.controller;

import com.scwms.analytics.domain.AlertStatus;
import com.scwms.analytics.dto.CaptureSnapshotRequest;
import com.scwms.analytics.dto.KpiSnapshotResponse;
import com.scwms.analytics.dto.OperationalAlertResponse;
import com.scwms.analytics.dto.SupplyChainOverviewResponse;
import com.scwms.analytics.service.AnalyticsService;
import com.scwms.common.web.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsService getAnalyticsService() {
        return analyticsService;
    }

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    @PreAuthorize("isAuthenticated()")
    public SupplyChainOverviewResponse getOverview() {
        return analyticsService.getLiveOverview();
    }

    @PostMapping("/snapshots")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'ANALYST')")
    public KpiSnapshotResponse captureSnapshot(@Valid @RequestBody CaptureSnapshotRequest request) {
        return analyticsService.captureSnapshot(request);
    }

    @GetMapping("/snapshots")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<KpiSnapshotResponse> listSnapshots(@PageableDefault(size = 20) Pageable pageable) {
        return analyticsService.listSnapshots(pageable);
    }

    @PostMapping("/alerts/sync")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'ANALYST')")
    public List<OperationalAlertResponse> syncAlerts() {
        return analyticsService.syncLowStockAlerts();
    }

    @GetMapping("/alerts")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<OperationalAlertResponse> listAlerts(
            @RequestParam(required = false) AlertStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return analyticsService.listAlerts(status, pageable);
    }

    @PatchMapping("/alerts/{id}/acknowledge")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'ANALYST')")
    public OperationalAlertResponse acknowledgeAlert(@PathVariable UUID id) {
        return analyticsService.acknowledgeAlert(id);
    }
}