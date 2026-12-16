-- ============================================================================
-- SCWMS Supply Chain Analytics & Reporting Service - Initial Schema (V1)
-- ============================================================================

CREATE TABLE kpi_snapshots (
                               id                       UUID PRIMARY KEY,
                               snapshot_label           VARCHAR(100)   NOT NULL,
                               total_warehouses         INTEGER        NOT NULL DEFAULT 0,
                               active_skus              INTEGER        NOT NULL DEFAULT 0,
                               low_stock_count          INTEGER        NOT NULL DEFAULT 0,
                               total_stock_value        NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
                               open_purchase_orders     INTEGER        NOT NULL DEFAULT 0,
                               pending_customer_orders  INTEGER        NOT NULL DEFAULT 0,
                               dispatched_orders        INTEGER        NOT NULL DEFAULT 0,
                               captured_by              VARCHAR(120)   NOT NULL,
                               captured_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE operational_alerts (
                                    id               UUID PRIMARY KEY,
                                    alert_type       VARCHAR(40)  NOT NULL,
                                    severity         VARCHAR(20)  NOT NULL,
                                    source_service   VARCHAR(60)  NOT NULL,
                                    reference_key    VARCHAR(120) NOT NULL,
                                    title            VARCHAR(200) NOT NULL,
                                    message          VARCHAR(500) NOT NULL,
                                    status           VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
                                    acknowledged_by  VARCHAR(120),
                                    acknowledged_at  TIMESTAMPTZ,
                                    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_entries (
                               id              BIGSERIAL    PRIMARY KEY,
                               occurred_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                               actor           VARCHAR(120) NOT NULL,
                               actor_id        VARCHAR(120),
                               action          VARCHAR(80)  NOT NULL,
                               entity_type     VARCHAR(80)  NOT NULL,
                               entity_id       VARCHAR(120),
                               outcome         VARCHAR(30)  NOT NULL,
                               details         VARCHAR(1000),
                               correlation_id  VARCHAR(64)
);

-- Performance Indexes
CREATE INDEX idx_kpi_snapshots_captured_at ON kpi_snapshots(captured_at DESC);
CREATE INDEX idx_operational_alerts_status ON operational_alerts(status);
CREATE INDEX idx_operational_alerts_ref_status ON operational_alerts(reference_key, status);
CREATE INDEX idx_audit_entries_entity ON audit_entries(entity_type, entity_id);