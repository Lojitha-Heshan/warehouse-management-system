package com.scwms.analytics.service;

import com.scwms.analytics.client.NotificationServiceClient;
import com.scwms.analytics.client.SupplyChainAggregatorClient;
import com.scwms.analytics.client.SupplyChainAggregatorClient.AggregatedMetrics;
import com.scwms.analytics.domain.AlertSeverity;
import com.scwms.analytics.domain.AlertStatus;
import com.scwms.analytics.dto.*;
import com.scwms.analytics.entity.KpiSnapshot;
import com.scwms.analytics.entity.OperationalAlert;
import com.scwms.analytics.repository.KpiSnapshotRepository;
import com.scwms.analytics.repository.OperationalAlertRepository;
import com.scwms.common.CurrentUser;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.scwms.analytics.config.AnalyticsCacheConfig;
import org.springframework.cache.annotation.CacheEvict;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class AnalyticsService {

    private final SupplyChainAggregatorClient aggregatorClient;
    private final NotificationServiceClient notificationClient;
    private final KpiSnapshotRepository snapshotRepository;
    private final OperationalAlertRepository alertRepository;
    private final AuditService auditService;

    public AnalyticsService(
            SupplyChainAggregatorClient aggregatorClient,
            NotificationServiceClient notificationClient,
            KpiSnapshotRepository snapshotRepository,
            OperationalAlertRepository alertRepository,
            AuditService auditService
    ) {
        this.aggregatorClient = aggregatorClient;
        this.notificationClient = notificationClient;
        this.snapshotRepository = snapshotRepository;
        this.alertRepository = alertRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public SupplyChainOverviewResponse getLiveOverview() {
        AggregatedMetrics metrics = aggregatorClient.collectCachedMetrics();        long openAlerts = alertRepository.findByStatusOrderByCreatedAtDesc(AlertStatus.OPEN, Pageable.unpaged())
                .getTotalElements();

        return new SupplyChainOverviewResponse(
                metrics.totalWarehouses(),
                metrics.activeSkus(),
                metrics.lowStockCount(),
                metrics.totalStockValue(),
                metrics.openPurchaseOrders(),
                metrics.pendingCustomerOrders(),
                metrics.dispatchedOrders(),
                openAlerts,
                metrics.lowStockItems(),
                metrics.degradedServices(),
                Instant.now()
        );
    }

    @Transactional
    public KpiSnapshotResponse captureSnapshot(CaptureSnapshotRequest req) {
        AggregatedMetrics metrics = aggregatorClient.collectLiveMetrics();
        String actor = CurrentUser.get().map(CurrentUser::username).orElse("system");

        KpiSnapshot snapshot = new KpiSnapshot(
                req.snapshotLabel().trim(),
                metrics.totalWarehouses(),
                metrics.activeSkus(),
                metrics.lowStockCount(),
                metrics.totalStockValue(),
                metrics.openPurchaseOrders(),
                metrics.pendingCustomerOrders(),
                metrics.dispatchedOrders(),
                actor
        );
        KpiSnapshot saved = snapshotRepository.save(snapshot);

        auditService.log(
                "CAPTURE_KPI_SNAPSHOT",
                "KPI_SNAPSHOT",
                saved.getId().toString(),
                "SUCCESS",
                "Captured snapshot '" + saved.getSnapshotLabel() + "' stockValue=" + saved.getTotalStockValue()
        );
        return KpiSnapshotResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<KpiSnapshotResponse> listSnapshots(Pageable pageable) {
        Page<KpiSnapshot> page = snapshotRepository.findAllByOrderByCapturedAtDesc(pageable);
        return PageResponse.from(page.map(KpiSnapshotResponse::from));
    }

    @Transactional
    @CacheEvict(cacheNames = AnalyticsCacheConfig.METRICS_CACHE, allEntries = true)
    public List<OperationalAlertResponse> syncLowStockAlerts() {
        AggregatedMetrics metrics = aggregatorClient.collectLiveMetrics();
        List<OperationalAlert> created = new ArrayList<>();
        int notificationsSent = 0;

        for (LowStockItemAlertDto item : metrics.lowStockItems()) {
            String refKey = "LOW_STOCK:" + item.warehouseCode() + ":" + item.sku();
            boolean alreadyActive = alertRepository.existsByReferenceKeyAndStatusIn(
                    refKey,
                    List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED)
            );
            if (!alreadyActive) {
                AlertSeverity severity = item.availableQty() == 0 ? AlertSeverity.CRITICAL : AlertSeverity.WARNING;
                OperationalAlert alert = new OperationalAlert(
                        "LOW_STOCK",
                        severity,
                        "warehouse-inventory-service",
                        refKey,
                        "Low stock for " + item.sku() + " at " + item.warehouseCode(),
                        String.format("%s (%s) in %s has availableQty=%d (reorderLevel=%d)",
                                item.itemName(), item.sku(), item.warehouseCode(),
                                item.availableQty(), item.reorderLevel())
                );
                OperationalAlert savedAlert = alertRepository.save(alert);
                created.add(savedAlert);

                if (notificationClient.sendLowStockAlertNotification(savedAlert)) {
                    notificationsSent++;
                }
            }
        }

        auditService.log(
                "SYNC_LOW_STOCK_ALERTS",
                "OPERATIONAL_ALERT",
                "BATCH",
                "SUCCESS",
                "Scanned low-stock items=" + metrics.lowStockItems().size()
                        + ", newlyCreatedAlerts=" + created.size()
                        + ", notificationsSent=" + notificationsSent
        );
        return created.stream().map(OperationalAlertResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<OperationalAlertResponse> listAlerts(AlertStatus status, Pageable pageable) {
        Page<OperationalAlert> page = (status != null)
                ? alertRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : alertRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PageResponse.from(page.map(OperationalAlertResponse::from));
    }

    @Transactional
    public OperationalAlertResponse acknowledgeAlert(UUID alertId) {
        OperationalAlert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND",
                        "Operational alert not found: " + alertId));

        String actor = CurrentUser.get().map(CurrentUser::username).orElse("system");
        try {
            alert.acknowledge(actor);
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ALERT_TRANSITION", ex.getMessage());
        }

        OperationalAlert saved = alertRepository.save(alert);
        auditService.log(
                "ACKNOWLEDGE_ALERT",
                "OPERATIONAL_ALERT",
                saved.getId().toString(),
                "SUCCESS",
                "Acknowledged alert " + saved.getReferenceKey()
        );
        return OperationalAlertResponse.from(saved);
    }
}