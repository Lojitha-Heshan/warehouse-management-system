package com.scwms.analytics.service;

import com.scwms.analytics.client.NotificationServiceClient;
import com.scwms.analytics.client.SupplyChainAggregatorClient;
import com.scwms.analytics.client.SupplyChainAggregatorClient.AggregatedMetrics;
import com.scwms.analytics.domain.AlertSeverity;
import com.scwms.analytics.domain.AlertStatus;
import com.scwms.analytics.dto.CaptureSnapshotRequest;
import com.scwms.analytics.dto.KpiSnapshotResponse;
import com.scwms.analytics.dto.LowStockItemAlertDto;
import com.scwms.analytics.dto.OperationalAlertResponse;
import com.scwms.analytics.dto.SupplyChainOverviewResponse;
import com.scwms.analytics.entity.KpiSnapshot;
import com.scwms.analytics.entity.OperationalAlert;
import com.scwms.analytics.repository.KpiSnapshotRepository;
import com.scwms.analytics.repository.OperationalAlertRepository;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private SupplyChainAggregatorClient aggregatorClient;

    @Mock
    private NotificationServiceClient notificationClient;

    @Mock
    private KpiSnapshotRepository snapshotRepository;

    @Mock
    private OperationalAlertRepository alertRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AnalyticsService analyticsService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private AggregatedMetrics sampleMetrics(List<LowStockItemAlertDto> lowStock) {
        return new AggregatedMetrics(3, 25, lowStock.size(), new BigDecimal("1500.50"), 4, 6, 2, lowStock, List.of());
    }

    @Test
    void getLiveOverview_combinesCachedMetricsAndOpenAlertCount() {
        AggregatedMetrics metrics = sampleMetrics(List.of());
        when(aggregatorClient.collectCachedMetrics()).thenReturn(metrics);
        OperationalAlert alert = new OperationalAlert("LOW_STOCK", AlertSeverity.WARNING, "inv", "ref", "t", "m");
        when(alertRepository.findByStatusOrderByCreatedAtDesc(AlertStatus.OPEN, Pageable.unpaged()))
                .thenReturn(new PageImpl<>(List.of(alert), Pageable.unpaged(), 1));

        SupplyChainOverviewResponse overview = analyticsService.getLiveOverview();

        assertEquals(3, overview.totalWarehouses());
        assertEquals(25, overview.activeSkus());
        assertEquals(0, new BigDecimal("1500.50").compareTo(overview.totalStockValue()));
        assertEquals(1L, overview.openOperationalAlerts());
        assertNotNull(overview.generatedAt());
    }

    @Test
    void captureSnapshot_usesLiveMetricsCurrentUserAndAudits() {
        Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("u1").claim("preferred_username", "heshan").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        when(aggregatorClient.collectLiveMetrics()).thenReturn(sampleMetrics(List.of()));
        when(snapshotRepository.save(any(KpiSnapshot.class))).thenAnswer(inv -> inv.getArgument(0));

        KpiSnapshotResponse snapshot = analyticsService.captureSnapshot(new CaptureSnapshotRequest("  EOD Snapshot  "));

        assertEquals("EOD Snapshot", snapshot.snapshotLabel());
        assertEquals("heshan", snapshot.capturedBy());
        assertEquals(0, new BigDecimal("1500.50").compareTo(snapshot.totalStockValue()));
        verify(auditService).log(eq("CAPTURE_KPI_SNAPSHOT"), eq("KPI_SNAPSHOT"), eq(snapshot.id().toString()), eq("SUCCESS"), contains("EOD Snapshot"));
    }

    @Test
    void syncLowStockAlerts_assignsSeveritySkipsActiveAndCountsSentNotifications() {
        LowStockItemAlertDto zero = new LowStockItemAlertDto("w1", "WH-1", "i1", "SKU-1", "Bolt", 0, 10);
        LowStockItemAlertDto low = new LowStockItemAlertDto("w1", "WH-1", "i2", "SKU-2", "Nut", 3, 10);
        LowStockItemAlertDto dup = new LowStockItemAlertDto("w2", "WH-2", "i3", "SKU-3", "Washer", 1, 5);
        List<AlertStatus> activeStatuses = List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED);

        when(aggregatorClient.collectLiveMetrics()).thenReturn(sampleMetrics(List.of(zero, low, dup)));
        when(alertRepository.existsByReferenceKeyAndStatusIn("LOW_STOCK:WH-1:SKU-1", activeStatuses)).thenReturn(false);
        when(alertRepository.existsByReferenceKeyAndStatusIn("LOW_STOCK:WH-1:SKU-2", activeStatuses)).thenReturn(false);
        when(alertRepository.existsByReferenceKeyAndStatusIn("LOW_STOCK:WH-2:SKU-3", activeStatuses)).thenReturn(true);
        when(alertRepository.save(any(OperationalAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(notificationClient.sendLowStockAlertNotification(any(OperationalAlert.class)))
                .thenReturn(true, false);

        List<OperationalAlertResponse> created = analyticsService.syncLowStockAlerts();

        assertEquals(2, created.size());
        assertEquals(AlertSeverity.CRITICAL, created.get(0).severity());
        assertEquals("LOW_STOCK:WH-1:SKU-1", created.get(0).referenceKey());
        assertEquals(AlertSeverity.WARNING, created.get(1).severity());
        assertEquals("LOW_STOCK:WH-1:SKU-2", created.get(1).referenceKey());
        verify(auditService).log(
                eq("SYNC_LOW_STOCK_ALERTS"),
                eq("OPERATIONAL_ALERT"),
                eq("BATCH"),
                eq("SUCCESS"),
                contains("newlyCreatedAlerts=2, notificationsSent=1")
        );
    }

    @Test
    void acknowledgeAlert_transitionsOpenAndMapsErrors() {
        OperationalAlert open = new OperationalAlert("LOW_STOCK", AlertSeverity.WARNING, "inv", "LOW_STOCK:W:S", "T", "M");
        when(alertRepository.findById(open.getId())).thenReturn(Optional.of(open));
        when(alertRepository.save(any(OperationalAlert.class))).thenAnswer(inv -> inv.getArgument(0));

        OperationalAlertResponse acked = analyticsService.acknowledgeAlert(open.getId());
        assertEquals(AlertStatus.ACKNOWLEDGED, acked.status());
        assertEquals("system", acked.acknowledgedBy());
        verify(auditService).log(eq("ACKNOWLEDGE_ALERT"), eq("OPERATIONAL_ALERT"), eq(open.getId().toString()), eq("SUCCESS"), contains("LOW_STOCK:W:S"));

        ApiException invalid = assertThrows(ApiException.class, () -> analyticsService.acknowledgeAlert(open.getId()));
        assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatus());
        assertEquals("INVALID_ALERT_TRANSITION", invalid.getCode());

        UUID missing = UUID.randomUUID();
        when(alertRepository.findById(missing)).thenReturn(Optional.empty());
        ApiException notFound = assertThrows(ApiException.class, () -> analyticsService.acknowledgeAlert(missing));
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
        assertEquals("ALERT_NOT_FOUND", notFound.getCode());
    }

    @Test
    void listSnapshotsAndListAlerts_delegateProperly() {
        Pageable pageable = PageRequest.of(0, 10);
        KpiSnapshot snap = new KpiSnapshot("S1", 1, 2, 0, BigDecimal.TEN, 1, 1, 0, "sys");
        OperationalAlert alert = new OperationalAlert("LOW_STOCK", AlertSeverity.INFO, "inv", "ref", "t", "m");
        Page<KpiSnapshot> snapPage = new PageImpl<>(List.of(snap), pageable, 1);
        Page<OperationalAlert> alertPage = new PageImpl<>(List.of(alert), pageable, 1);

        when(snapshotRepository.findAllByOrderByCapturedAtDesc(pageable)).thenReturn(snapPage);
        when(alertRepository.findByStatusOrderByCreatedAtDesc(AlertStatus.OPEN, pageable)).thenReturn(alertPage);
        when(alertRepository.findAllByOrderByCreatedAtDesc(pageable)).thenReturn(alertPage);

        PageResponse<KpiSnapshotResponse> snaps = analyticsService.listSnapshots(pageable);
        PageResponse<OperationalAlertResponse> filtered = analyticsService.listAlerts(AlertStatus.OPEN, pageable);
        PageResponse<OperationalAlertResponse> all = analyticsService.listAlerts(null, pageable);

        assertNotNull(snaps);
        assertNotNull(filtered);
        assertNotNull(all);
        verify(snapshotRepository).findAllByOrderByCapturedAtDesc(pageable);
        verify(alertRepository).findByStatusOrderByCreatedAtDesc(AlertStatus.OPEN, pageable);
        verify(alertRepository).findAllByOrderByCreatedAtDesc(pageable);
    }
}
