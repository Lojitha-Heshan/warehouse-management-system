package com.scwms.analytics.entity;

import com.scwms.analytics.domain.AlertSeverity;
import com.scwms.analytics.domain.AlertStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OperationalAlertTest {

    @Test
    void acknowledgeAndResolve_enforceOpenTransition() {
        OperationalAlert alert = new OperationalAlert(
                "LOW_STOCK", AlertSeverity.CRITICAL, "warehouse-inventory-service",
                "LOW_STOCK:WH-1:SKU-1", "Title", "Message"
        );
        assertEquals(AlertStatus.OPEN, alert.getStatus());

        alert.acknowledge("heshan");
        assertEquals(AlertStatus.ACKNOWLEDGED, alert.getStatus());
        assertEquals("heshan", alert.getAcknowledgedBy());
        assertNotNull(alert.getAcknowledgedAt());

        assertThrows(IllegalStateException.class, () -> alert.acknowledge("other"));

        alert.resolve();
        assertEquals(AlertStatus.RESOLVED, alert.getStatus());
        assertThrows(IllegalStateException.class, () -> alert.acknowledge("other"));
    }
}
