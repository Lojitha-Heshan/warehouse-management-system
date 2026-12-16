-- ============================================================================
-- SCWMS Warehouse & Inventory Service - Initial Schema (V1)
-- ============================================================================

CREATE TABLE warehouses (
                            id              UUID PRIMARY KEY,
                            code            VARCHAR(32)  NOT NULL UNIQUE,
                            name            VARCHAR(150) NOT NULL,
                            location        VARCHAR(255) NOT NULL,
                            capacity_units  INTEGER      NOT NULL CHECK (capacity_units >= 0),
                            status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                            created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                            updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE catalog_items (
                               id               UUID PRIMARY KEY,
                               sku              VARCHAR(64)    NOT NULL UNIQUE,
                               name             VARCHAR(150)   NOT NULL,
                               description      TEXT,
                               category         VARCHAR(80),
                               unit_of_measure  VARCHAR(20)    NOT NULL DEFAULT 'UNIT',
                               reorder_level    INTEGER        NOT NULL DEFAULT 10 CHECK (reorder_level >= 0),
                               unit_cost        NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (unit_cost >= 0),
                               active           BOOLEAN        NOT NULL DEFAULT TRUE,
                               created_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
                               updated_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE stock_balances (
                                id            UUID PRIMARY KEY,
                                warehouse_id  UUID        NOT NULL REFERENCES warehouses(id),
                                item_id       UUID        NOT NULL REFERENCES catalog_items(id),
                                on_hand_qty   INTEGER     NOT NULL DEFAULT 0 CHECK (on_hand_qty >= 0),
                                reserved_qty  INTEGER     NOT NULL DEFAULT 0 CHECK (reserved_qty >= 0),
                                updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                                version       BIGINT      NOT NULL DEFAULT 0,
                                CONSTRAINT uq_stock_warehouse_item UNIQUE (warehouse_id, item_id),
                                CONSTRAINT chk_reserved_le_on_hand CHECK (reserved_qty <= on_hand_qty)
);

CREATE TABLE stock_movements (
                                 id                UUID PRIMARY KEY,
                                 reference_number  VARCHAR(64)  NOT NULL,
                                 warehouse_id      UUID         NOT NULL REFERENCES warehouses(id),
                                 item_id           UUID         NOT NULL REFERENCES catalog_items(id),
                                 movement_type     VARCHAR(30)  NOT NULL,
                                 quantity          INTEGER      NOT NULL CHECK (quantity > 0),
                                 balance_after     INTEGER      NOT NULL CHECK (balance_after >= 0),
                                 reason            VARCHAR(500),
                                 performed_by      VARCHAR(120) NOT NULL,
                                 occurred_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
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
CREATE INDEX idx_warehouses_status ON warehouses(status);
CREATE INDEX idx_catalog_items_active ON catalog_items(active);
CREATE INDEX idx_stock_balances_warehouse ON stock_balances(warehouse_id);
CREATE INDEX idx_stock_balances_item ON stock_balances(item_id);
CREATE INDEX idx_stock_movements_wh_item ON stock_movements(warehouse_id, item_id);
CREATE INDEX idx_stock_movements_ref ON stock_movements(reference_number);
CREATE INDEX idx_audit_entries_entity ON audit_entries(entity_type, entity_id);