-- ============================================================================
-- SCWMS Multi-Database & Least-Privilege User Initialization
-- Runs automatically when the PostgreSQL container initializes for the 1st time
-- ============================================================================

-- 1. Keycloak Identity & Access Management (OIDC Provider)
CREATE USER keycloak_user WITH PASSWORD 'keycloak_pass';
CREATE DATABASE keycloak OWNER keycloak_user;

-- 2. Procurement Service (Suppliers, Products, Purchase Orders)
CREATE USER procurement_user WITH PASSWORD 'procurement_pass';
CREATE DATABASE scwms_procurement OWNER procurement_user;

-- 3. Warehouse & Inventory Service (Warehouses, Bins, GRN, Stock Ledger)
CREATE USER inventory_user WITH PASSWORD 'inventory_pass';
CREATE DATABASE scwms_inventory OWNER inventory_user;

-- 4. Fulfilment Service (Orders, Reservations, Pick, Pack, Shipments)
CREATE USER fulfilment_user WITH PASSWORD 'fulfilment_pass';
CREATE DATABASE scwms_fulfilment OWNER fulfilment_user;

-- 5. Notification Service (In-App Alerts & SSE History)
CREATE USER notification_user WITH PASSWORD 'notification_pass';
CREATE DATABASE scwms_notification OWNER notification_user;