-- ============================================================================
-- SCWMS Notification & Alert Delivery Service - Initial Schema (V1)
-- ============================================================================

CREATE TABLE notifications (
                               id                   UUID PRIMARY KEY,
                               channel              VARCHAR(30)   NOT NULL,
                               event_type           VARCHAR(60)   NOT NULL,
                               severity             VARCHAR(20)   NOT NULL,
                               recipient            VARCHAR(160)  NOT NULL,
                               subject              VARCHAR(200)  NOT NULL,
                               body                 VARCHAR(2000) NOT NULL,
                               source_service       VARCHAR(60)   NOT NULL,
                               reference_key        VARCHAR(120),
                               idempotency_key      VARCHAR(160),
                               status               VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
                               provider_message_id  VARCHAR(120),
                               error_message        VARCHAR(500),
                               sent_at              TIMESTAMPTZ,
                               read_at              TIMESTAMPTZ,
                               created_by           VARCHAR(120)  NOT NULL,
                               created_at           TIMESTAMPTZ   NOT NULL DEFAULT NOW()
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

-- Indexes & Idempotency Guard
CREATE UNIQUE INDEX uq_notifications_idempotency_key
    ON notifications(idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_notifications_status_created ON notifications(status, created_at DESC);
CREATE INDEX idx_notifications_recipient_created ON notifications(recipient, created_at DESC);
CREATE INDEX idx_notifications_event_type ON notifications(event_type);
CREATE INDEX idx_notifications_reference_key ON notifications(reference_key);
CREATE INDEX idx_audit_entries_entity ON audit_entries(entity_type, entity_id);