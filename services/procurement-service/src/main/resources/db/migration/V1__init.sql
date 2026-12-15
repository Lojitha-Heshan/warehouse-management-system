-- ============================================================================
-- SCWMS Procurement Service - Initial Schema (V1)
-- ============================================================================

CREATE TABLE suppliers (
                           id              UUID PRIMARY KEY,
                           code            VARCHAR(32)  NOT NULL UNIQUE,
                           name            VARCHAR(150) NOT NULL,
                           contact_email   VARCHAR(150) NOT NULL,
                           phone           VARCHAR(40),
                           address         TEXT,
                           status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                           created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                           updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE purchase_orders (
                                 id                      UUID PRIMARY KEY,
                                 po_number               VARCHAR(40)    NOT NULL UNIQUE,
                                 supplier_id             UUID           NOT NULL REFERENCES suppliers(id),
                                 warehouse_id            UUID           NOT NULL,
                                 status                  VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
                                 expected_delivery_date  DATE,
                                 total_amount            NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
                                 currency                VARCHAR(3)     NOT NULL DEFAULT 'USD',
                                 notes                   TEXT,
                                 created_by              VARCHAR(100)   NOT NULL,
                                 approved_by             VARCHAR(100),
                                 created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
                                 updated_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
                                 version                 BIGINT         NOT NULL DEFAULT 0
);

CREATE TABLE purchase_order_lines (
                                      id                  UUID PRIMARY KEY,
                                      purchase_order_id   UUID           NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
                                      sku                 VARCHAR(64)    NOT NULL,
                                      product_name        VARCHAR(150)   NOT NULL,
                                      ordered_qty         INTEGER        NOT NULL CHECK (ordered_qty > 0),
                                      received_qty        INTEGER        NOT NULL DEFAULT 0 CHECK (received_qty >= 0),
                                      unit_price          NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
                                      line_total          NUMERIC(14, 2) NOT NULL CHECK (line_total >= 0)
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
CREATE INDEX idx_suppliers_status ON suppliers(status);
CREATE INDEX idx_purchase_orders_supplier_id ON purchase_orders(supplier_id);
CREATE INDEX idx_purchase_orders_status ON purchase_orders(status);
CREATE INDEX idx_po_lines_po_id ON purchase_order_lines(purchase_order_id);
CREATE INDEX idx_audit_entries_entity ON audit_entries(entity_type, entity_id);