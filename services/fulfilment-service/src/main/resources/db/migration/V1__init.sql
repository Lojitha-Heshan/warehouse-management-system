-- ============================================================================
-- SCWMS Order Fulfilment & Shipment Service - Initial Schema (V1)
-- ============================================================================

CREATE TABLE customer_orders (
                                 id                UUID PRIMARY KEY,
                                 order_number      VARCHAR(40)  NOT NULL UNIQUE,
                                 customer_name     VARCHAR(150) NOT NULL,
                                 customer_email    VARCHAR(150),
                                 shipping_address  VARCHAR(500) NOT NULL,
                                 warehouse_id      UUID         NOT NULL,
                                 status            VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
                                 notes             VARCHAR(500),
                                 created_by        VARCHAR(120) NOT NULL,
                                 created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                                 updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE customer_order_lines (
                                      id          UUID PRIMARY KEY,
                                      order_id    UUID           NOT NULL REFERENCES customer_orders(id) ON DELETE CASCADE,
                                      item_id     UUID           NOT NULL,
                                      sku         VARCHAR(64)    NOT NULL,
                                      item_name   VARCHAR(150)   NOT NULL,
                                      quantity    INTEGER        NOT NULL CHECK (quantity > 0),
                                      unit_price  NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (unit_price >= 0)
);

CREATE TABLE shipments (
                           id               UUID PRIMARY KEY,
                           shipment_number  VARCHAR(40)  NOT NULL UNIQUE,
                           order_id         UUID         NOT NULL UNIQUE REFERENCES customer_orders(id),
                           carrier          VARCHAR(100) NOT NULL,
                           tracking_number  VARCHAR(100) NOT NULL UNIQUE,
                           status           VARCHAR(30)  NOT NULL DEFAULT 'DISPATCHED',
                           dispatched_by    VARCHAR(120) NOT NULL,
                           dispatched_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                           delivered_at     TIMESTAMPTZ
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
CREATE INDEX idx_customer_orders_status ON customer_orders(status);
CREATE INDEX idx_customer_orders_warehouse ON customer_orders(warehouse_id);
CREATE INDEX idx_customer_order_lines_order ON customer_order_lines(order_id);
CREATE INDEX idx_shipments_status ON shipments(status);
CREATE INDEX idx_audit_entries_entity ON audit_entries(entity_type, entity_id);