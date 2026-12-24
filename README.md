# SCWMS — Supply Chain & Warehouse Management System

> **An end-to-end, microservices-based warehouse operations platform** built with **Next.js 16**, **6 Spring Boot microservices** (5 core domain services + API Gateway), **Keycloak (OIDC/RBAC)**, **PostgreSQL**, **Valkey**, and **Apache Kafka** — designed to mirror how a real commercial **Hardware & Construction Supply** warehouse operates from receiving stock to customer delivery and live KPI monitoring.

![Next.js](https://img.shields.io/badge/Frontend-Next.js%2016.5.3-black?logo=next.js)
![Spring Boot](https://img.shields.io/badge/Backend-Spring%20Boot%20(6%20Services)-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/Database-PostgreSQL-4169E1?logo=postgresql&logoColor=white)
![Keycloak](https://img.shields.io/badge/Auth-Keycloak%20OIDC-008AAA?logo=keycloak&logoColor=white)
![Kafka](https://img.shields.io/badge/Messaging-Apache%20Kafka-231F20?logo=apachekafka)
![Valkey](https://img.shields.io/badge/Cache-Valkey-FF4F00)
![Docker](https://img.shields.io/badge/Runtime-Docker%20Compose-2496ED?logo=docker&logoColor=white)

---

## Table of Contents

1. [What Is SCWMS? (Plain-English Overview)](#1-what-is-scwms-plain-english-overview)
2. [Why This Project Matters & Key Features](#2-why-this-project-matters--key-features)
3. [System Architecture](#3-system-architecture)
4. [Tech Stack & Why Each Tool Is Used](#4-tech-stack--why-each-tool-is-used)
5. [Microservices & API Overview](#5-microservices--api-overview)
6. [How the Whole System Works (Cycle & Job Roles)](#6-how-the-whole-system-works-cycle--job-roles)
7. [Real-World Walkthrough Example (Hardware & Construction)](#7-real-world-walkthrough-example-hardware--construction)
8. [Understanding Key Warehouse Terms (Beginner Glossary)](#8-understanding-key-warehouse-terms-beginner-glossary)
9. [Kafka Resilience & REST Fallback (P2 Hardening)](#9-kafka-resilience--rest-fallback-p2-hardening)
10. [Frontend Polish, UX & Completed QA Checklist](#10-frontend-polish-ux--completed-qa-checklist)
11. [Screenshots Showcase](#11-screenshots-showcase)
12. [Project Structure](#12-project-structure)
13. [Getting Started Locally (Docker Compose)](#13-getting-started-locally-docker-compose)
14. [Safe Database Cleanup & Showcase Reset](#14-safe-database-cleanup--showcase-reset)
15. [Security & Role-Based Access Control (RBAC)](#15-security--role-based-access-control-rbac)
16. [Roadmap & Future Enhancements](#16-roadmap--future-enhancements)
17. [Author & License](#17-author--license)

---

## 1. What Is SCWMS? (Plain-English Overview)

If you have never worked inside a warehouse, imagine trying to manage 500 bags of cement, 100 rolls of electrical cable, and dozens of drills using only paper notebooks or Excel sheets:

- Someone sells 200 bags twice because two staff members looked at an outdated sheet (**overselling**).
- Someone types "+500 bags" into stock without manager approval or checking whether the lorry actually arrived (**no audit trail**).
- Cement runs out completely before anyone notices it is time to reorder (**no alerts**).
- Managers have no idea what the warehouse's total inventory is worth *right now* (**no real-time KPIs**).

**SCWMS (Staff Operations Console)** solves all of these problems in one integrated web portal. Every real warehouse action follows a strict, auditable workflow across dedicated microservices — so stock only increases after a verified **Goods Received Note (GRN)**, stock is **reserved** before it is **dispatched**, every event is logged and traceable via **`X-Correlation-Id`**, and executives get live metrics on a single dashboard.

---

## 2. Why This Project Matters & Key Features

### Real-World Business Workflows
- **Master Data Setup:** Register physical warehouse facilities (`WH-CMB-01`) and product catalog items (`SKU`s) with units of measure, unit costs, and reorder levels.
- **Hierarchical Catalog Categories:** Supports structured `Main > Sub-Category` selection (formatted with ` > `, max 80 characters) tailored for Sri Lankan construction, electrical, steel & reinforcement, and plumbing supply chains.
- **LKR Currency Default (Web Console):** Procurement and purchase order forms in `web/` default to **`LKR`** for local supplier quotes and estimated totals.
- **Approved Vendor Directory:** Manage approved suppliers/manufacturers separately from SKUs so one supplier can fulfill many different products over time.
- **Strict Inbound Lifecycle (Stock In):** `DRAFT → SUBMITTED → APPROVED → RECEIVED (GRN)`. Drafts lock after submission to prevent unauthorized edits. Supports both **full** and **partial receipts**.
- **Strict Outbound Lifecycle (Stock Out):** `PENDING → RESERVED → DISPATCHED → IN TRANSIT → DELIVERED`. Reserving stock locks `Available` inventory without prematurely removing `On Hand` stock — eliminating overselling.
- **Immutable Stock Movements Ledger:** Every `IN` and `OUT` inventory change is recorded with balances and history.
- **Automated Low-Stock Alerts & Watchlist:** Scans live stock against each SKU's `Reorder Level` and surfaces shortfalls automatically.
- **Point-in-Time KPI Snapshots:** Captures permanent historical snapshots (e.g., `Daily Close 2026-12-23`) because live dashboards change every minute.
- **Event-Driven Notifications & Audit Log:** Automatically logs operational events (e.g., `EMAIL / ORDER_DISPATCHED` triggered by `fulfilment-service`) with `Total`, `Pending`, `Sent`, `Failed`, and `Read` counters, plus manual staff alert sending (simulated delivery mode by default).

### Engineering & Production-Readiness Features
- **6 Independent Spring Boot Microservices** (API Gateway at `localhost:8080` + 5 core domain services).
- **Database-per-Service Isolation:** Separate PostgreSQL databases (`scwms_*`) managed by Flyway migrations (`flyway_schema_history`).
- **Centralized IAM:** Keycloak OIDC authentication (`scwms-web` client, API audience `aud: scwms-api`) with role-gated actions and Segregation of Duties.
- **Fail-Fast Messaging:** Apache Kafka with tuned producer timeouts (`max.block.ms: 3000`, `request.timeout.ms: 3000`, `delivery.timeout.ms: 5000`) plus **REST fallback** so the system remains usable even if Kafka is offline (`29/30` E2E smoke tests passing with Kafka stopped).
- **Request Tracing:** Every mutation and dashboard fetch exposes a copyable **`X-Correlation-Id`** inside the UI `FeedbackBanner` and Overview header for effortless debugging.
- **Responsive Next.js 16 Portal (`web/` / OIDC client `scwms-web`):** Skeleton shimmer loaders, sticky-header responsive tables, custom `ConfirmModal` dialogs (`Esc` + backdrop close), `PoStatusStepper`, and 401 session-expired warning banner.

---

## 3. System Architecture

Here is how a single button click in the browser travels through SCWMS:

```mermaid
flowchart TB
    User([Warehouse Staff / Manager / Admin])
    Web["web/ (Next.js 16 Portal)<br/>OIDC Client: scwms-web"]
    KC["Keycloak (IAM / OIDC)<br/>Issues JWT (aud: scwms-api)"]
    GW["API Gateway<br/>http://localhost:8080"]

    subgraph Services["Spring Boot Microservices"]
        Inv["warehouse-inventory-service<br/>(/api/warehouses, /api/items,<br/>/api/inventory, /api/stock-movements)"]
        Proc["procurement-service<br/>(/api/suppliers, /api/purchase-orders)"]
        Fulf["fulfilment-service<br/>(/api/orders, /api/shipments)"]
        Analyt["analytics-service<br/>(/api/analytics, /api/analytics/overview)"]
        Notif["notification-service<br/>(/api/notifications)"]
    end

    subgraph Infra["Data, Cache & Messaging"]
        PG[("PostgreSQL<br/>(scwms_* DBs + Keycloak DB)")]
        VK[("Valkey<br/>(Caching)")]
        KF{{"Apache Kafka<br/>(Async Events + REST Fallback)"}}
    end

    User --> Web
    Web -- "1. Login & Token" --> KC
    Web -- "2. API Request + Bearer JWT" --> GW
    GW -- "3. Validate JWT & Route" --> Inv
    GW --> Proc
    GW --> Fulf
    GW --> Analyt
    GW --> Notif

    Proc -- "GRN Receive (Stock In)" --> Inv
    Fulf -- "Reserve / Dispatch (Stock Out)" --> Inv
    Fulf -. "ORDER_DISPATCHED" .-> KF
    Analyt -. "Low-Stock Alerts" .-> KF
    KF -. "Consume Event" .-> Notif
    Analyt -- "Aggregate KPIs" --> Inv
    Analyt --> Proc
    Analyt --> Fulf

    Services --> PG
    Services --> VK
```

### How to Read This Diagram (Beginner Explanation)
1. **You never talk directly to a database or internal microservice.** Every request from the Next.js portal (`web/`) goes through the **API Gateway** (`http://localhost:8080`) with a signed **Keycloak JWT token**.
2. **Each microservice owns its own business domain and its own PostgreSQL database.** For example, `procurement-service` manages suppliers and Purchase Orders, while `warehouse-inventory-service` is the single source of truth for stock quantities.
3. **Kafka handles background events (like logging/dispatching notifications)** so a user doesn't get stuck waiting. If Kafka is down, **fail-fast timeouts + REST fallback** prevent requests from hanging forever.
4. **Valkey** caches frequently read data for faster responses.
5. **Keycloak** handles logins, passwords, tokens, and roles so microservices don't duplicate authentication code.

---

## 4. Tech Stack & Why Each Tool Is Used

| Layer | Technology | Why We Used It (Plain English) |
| :--- | :--- | :--- |
| **Frontend Console** | **Next.js 16.5.3** (`web/`, OIDC client `scwms-web`) | Modern React framework with clean App Router architecture, fast rendering, responsive staff dashboards, and smooth UX. |
| **Backend Microservices** | **Spring Boot** (6 services) | Industry-standard Java framework for reliable, modular, scalable REST APIs and enterprise business rules. |
| **API Gateway** | Spring Boot Gateway (`localhost:8080`) | Single entry point for the frontend — hides internal service ports, routes `/api/*` calls, and enforces consistent policies. |
| **Authentication & RBAC** | **Keycloak** (OIDC / JWT) | Production-grade identity provider (`scwms-web` client, `aud: scwms-api`). Manages logins and role permissions cleanly outside app code. |
| **Primary Database** | **PostgreSQL** (`scwms_*` + Keycloak) | Rock-solid relational database for financial/inventory data where ACID transactions matter (you cannot lose half a stock movement). |
| **Database Migrations** | **Flyway** (`flyway_schema_history`) | Keeps database tables versioned and reproducible automatically every time services start. |
| **Caching Layer** | **Valkey** | Fast in-memory key-value store (Redis-compatible) to speed up repeated reads and reduce DB load. |
| **Event Streaming** | **Apache Kafka** | Decouples services asynchronously — e.g., when an order is dispatched, `fulfilment-service` emits an event and `notification-service` logs/dispatches it independently (simulated mode by default). |
| **Containerization** | **Docker Compose** (`full` profile) | Starts the entire multi-service system (frontend, backend, DBs, Keycloak, Valkey, Kafka) with one consistent setup on any machine. |
| **Tracing** | **`X-Correlation-Id`** | Tags every request with a unique ID shown in the UI so developers can trace a failed call across services in seconds. |

---

## 5. Microservices & API Overview

SCWMS consists of **6 Spring Boot microservices** (the API Gateway at `localhost:8080` plus the 5 core domain services below):

| # | Service | Core Responsibility | Key API Routes |
| :-: | :--- | :--- | :--- |
| 1 | **API Gateway** | Single public entry point (`http://localhost:8080`), routes frontend requests to downstream services | Gateway front door for `/api/**` |
| 2 | **`warehouse-inventory-service`** | Facilities/warehouses, product SKU catalog, real-time stock balances (`On Hand / Reserved / Available`), stock movements ledger | `/api/warehouses`, `/api/items`, `/api/inventory`, `/api/stock-movements` |
| 3 | **`procurement-service`** | Approved supplier directory, Purchase Order (PO) lifecycle (`DRAFT → SUBMITTED → APPROVED → RECEIVED`), Goods Received Note (GRN) processing | `/api/suppliers`, `/api/purchase-orders` |
| 4 | **`fulfilment-service`** | Customer orders, stock reservation, shipment dispatch, carrier/tracking management (`PENDING → RESERVED → DISPATCHED → IN TRANSIT → DELIVERED`) | `/api/orders`, `/api/shipments` |
| 5 | **`analytics-service`** | Live Supply Chain Overview aggregation, Low-Stock Watchlist calculation, Operational Alerts sync/acknowledgement, historical KPI Snapshots | `/api/analytics`, `/api/analytics/overview` |
| 6 | **`notification-service`** | Event-driven dispatch log (Kafka/API), delivery status tracking (`TOTAL / PENDING / SENT / FAILED / READ`), manual alert sending (simulated mode by default) | `/api/notifications` |

> **Why separate `procurement-service` and `fulfilment-service` from `warehouse-inventory-service`?**  
> Because in real companies, buying from suppliers, selling/shipping to customers, and counting physical warehouse shelves are handled by **different teams** with different audit rules — separating them enforces clean boundaries and prevents one workflow bug from breaking the others.

> **Why 5 domain services (+ API Gateway) instead of 12–14 microservices?**  
> To avoid unnecessary over-fragmentation while keeping clean **Domain-Driven Design (DDD)** bounded contexts, closely related capabilities are consolidated (e.g., *Supplier + PO + Goods Receipt* inside `procurement-service`, *Warehouse + Inventory + Movements* inside `warehouse-inventory-service`, and *Order + Picking/Dispatch + Shipment* inside `fulfilment-service`). Authentication is handled directly by **Keycloak**, while specialized modules such as *Returns*, *Bin Location*, *Barcode/QR*, and *Live Carrier APIs* are queued for **Phase 2**.

---

## 6. How the Whole System Works (Cycle & Job Roles)

A real warehouse operates as a **continuous loop**. Here is the exact sequence from a brand-new empty system to a live executive dashboard:

```text
[1] Warehouses & Stock  →  [2] Procurement (Stock In)  →  [3] Fulfilment (Stock Out)
         ↑                                                           ↓
[5] Notifications (Log) ←  [4] Analytics & Alerts (Monitor)  ←  (Stock drops)
         ↓
[6] Overview Dashboard (Live Executive View of Everything)
```

| Step | Portal Module | Warehouse Job Role(s) | What Happens & Why | UI Permission Badges |
| :-: | :--- | :--- | :--- | :--- |
| **1** | **Warehouses & Stock** (`Stock Balances`, `Stock Movements`, `Warehouses`, `Catalog Items`) | **System Admin**, **Inventory Controller**, **Catalog Manager** | Registers storage locations (`WH-CMB-01`) and products (`SKU-CON-001`) with reorder levels and unit costs. Without this master data, no PO, order, or alert knows *where* stock lives or *what* it is worth. | `Master Data: Write`, `Movements: Write` |
| **2** | **Procurement** (`Suppliers`, `Purchase Orders`) | **Buyer / Procurement Officer** (create & submit)<br/>**Procurement / Ops Manager** (approve / cancel)<br/>**Receiving Officer / Storekeeper** (GRN receive) | Registers approved vendors, creates a Draft PO, submits it for approval (**Segregation of Duties** — the buyer cannot approve their own PO), gets manager sign-off, and records a **GRN** when the lorry arrives. Stock only goes **UP** on GRN confirmation. | `PO Write`, `Approve / Cancel`, `GRN Receive` |
| **3** | **Fulfilment** (`Customer Orders`, `Shipments`) | **Sales / Order Processing Officer** (create / cancel)<br/>**Fulfilment / Dispatch Officer** (reserve / dispatch)<br/>**Logistics Coordinator** (transit / delivered) | Records customer orders, **reserves** stock to avoid overselling, creates shipment details (carrier & tracking #) to **dispatch** (stock goes **DOWN** here), then marks `In Transit` and `Delivered`. | `Create / Cancel`, `Reserve / Dispatch` |
| **4** | **Analytics & Alerts** (`Operational Alerts`, `KPI Snapshots`) | **Warehouse Operations Manager**, **Supply Chain Analyst** | Runs **Sync Low-Stock Alerts** to detect SKUs at or below their reorder level, acknowledges alerts, and clicks **Capture Snapshot** (e.g., at day close) to store permanent historical KPI records. | `Operator Mode (Write Enabled)` |
| **5** | **Notifications** (`Notification History`) | **Ops Manager**, **Customer Support**, **System Admin** | Views automated Kafka/REST event logs (such as `ORDER_DISPATCHED` sent to a customer), checks for failures, and sends manual alerts via `+ Send Notification` when needed (simulated mode by default). | `Can Send` |
| **6** | **Overview** *(End-to-End View)* | **Operations Director / Executive / Admin** | Real-time single pane of glass showing Warehouses, Active SKUs, Low Stock Items, Total Stock Value, Open POs, Pending/Dispatched Orders, Open Alerts, and the Low-Stock Watchlist. | `Snapshot & Alert Actions Enabled` |

---

## 7. Real-World Walkthrough Example (Hardware & Construction)

To prove the entire platform end-to-end starting from a **100% clean database (`0` across every KPI)**, we ran a realistic **Hardware & Construction Supply** operations cycle.

### A. Warehouse Master Data (`WH-CMB-01`)
| Field | Value | Purpose |
| :--- | :--- | :--- |
| **Code** | `WH-CMB-01` | Unique short ID used across POs, APIs, and stock movements |
| **Name** | `Colombo Central Hub` | Human-readable display name in dropdowns and dashboards |
| **Capacity Units** | `1000` | Maximum storage capacity for space planning |
| **Location** | `Peliyagoda Industrial Zone, Colombo` | Physical dock address for suppliers and couriers |

### B. Full Hardware & Construction Showcase Catalog & Suppliers
*(Direct manufacturer/factory model — the vendor you send the PO and payment to)*

| SKU | Item Name | Category | UoM | Reorder Level | Unit Cost (LKR) | Demo Manufacturer / Supplier |
| :--- | :--- | :--- | :-: | :-: | --: | :--- |
| `SKU-CON-001` | **Portland Cement 50kg** | Construction | `BAG` | `20` | `2,350.00` | `SUP-INSEE-01` — INSEE Cement Lanka (`orders@insee-demo.lk`) |
| `SKU-ELC-001` | PVC Insulated Cable 2.5mm | Electrical | `ROLL` | `10` | `14,500.00` | `SUP-KELANI-01` — Kelani Cables PLC (`orders@kelani-demo.lk`) |
| `SKU-ELN-001` | Digital Multimeter | Electronics | `UNIT` | `5` | `8,500.00` | `SUP-ORANGE-01` — Orange Electric (`orders@orange-demo.lk`) |
| `SKU-TOL-001` | Cordless Hammer Drill 20V | Tools | `UNIT` | `5` | `28,500.00` | `SUP-BOSCH-01` — Bosch Power Tools Lanka (`orders@bosch-demo.lk`) |

> **Why aren't SKUs assigned inside the "Create Supplier" form?**  
> Because in real supply chains, one supplier can supply *many* different SKUs over time. Suppliers live independently in the vendor directory and are linked to **Warehouse + SKU + Quantity + Unit Price** inside each **Purchase Order**.

---

### C. Executed Transaction Trace (`SKU-CON-001` — Step-by-Step Math)

#### Step 1 — Procurement / Stock In (`PO-2026-001` → `GRN-2026-001`)
- **Supplier:** `SUP-INSEE-01 — INSEE Cement Lanka`
- **Destination:** `WH-CMB-01 — Colombo Central Hub` (`Deliver to Loading Bay 1 - dry storage`)
- **Order Line:** `500` × `LKR 2,350.00` = **`LKR 1,175,000.00`**
- **Expected Delivery:** `2026-12-23`
- **Workflow:** `1. DRAFT` → `2. SUBMITTED` → `3. APPROVED` (`admin / admin`) → **`GRN-2026-001`** (`All 500 bags received dry and undamaged at Bay 1`) → `4. RECEIVED`
- **Inventory Effect:** `On Hand: 0 → 500` | `Reserved: 0` | `Available: 500`

#### Step 2 — Fulfilment / Stock Out (`ORD-2026-001` → `SHP-2026-001`)
- **Customer:** `Metro Constructions (Pvt) Ltd` (`Construction@metro-demo.lk`)
- **Ship To:** `No. 45 Baseline Road, Colombo 09` (`Deliver before 4:00 PM - site gate B`)
- **Order Line:** `200` bags of `SKU-CON-001` × `2,350.00` = **`470,000.00`**
- **When `PENDING`:** `On Hand: 500` | `Reserved: 0` | `Available: 500`
- **When `RESERVED`:** `On Hand: 500` | `Reserved: 200` | `Available: 300` *(locked against overselling!)*
- **When `DISPATCHED`:** Carrier **`Lanka Heavy Transport`**, Tracking **`TRK-CMB-202601`**, Shipment **`SHP-2026-001`**
   - **Inventory Effect:** `On Hand: 500 → 300` | `Reserved: 200 → 0` | `Available: 300`
- **Completion:** `Mark In Transit` → `Mark Delivered`

#### Step 3 — Automated Event Notification
Automatically logged inside **Notifications & Event Log** (`Dec 23, 2026, 10:25 PM`):
- **Channel / Event:** `EMAIL` / `ORDER_DISPATCHED`
- **Severity:** `INFO`
- **Recipient:** `Construction@metro-demo.lk`
- **Subject:** `Order ORD-2026-001 dispatched` *(Source: `fulfilment-service`)*
- **Counters:** `TOTAL: 1` | `SENT: 1` | `PENDING: 0` | `FAILED: 0` | `READ: 0`

#### Step 4 — Historical KPI Snapshot
- **Label:** `Daily Close 2026-12-23` (saved permanently inside `analytics-service`)

#### Step 5 — Final Verified Live Overview (`Dec 23, 2026, 10:32:05 PM`)
| KPI Card | Before Walkthrough | After Walkthrough | Why That Exact Number? |
| :--- | :-: | :-: | :--- |
| **Total Warehouses** | `0` | **`1`** | `WH-CMB-01` registered |
| **Active SKUs** | `0` | **`2`** | 2 active SKUs tracked in catalog |
| **Low Stock Items** | `0` | **`0`** | Remaining `300` bags > Reorder Level (`20`) |
| **Total Stock Value** | `0.00` | **`705,000.00`** | `(500 - 200) = 300 bags × 2,350.00 = 705,000.00` |
| **Open Purchase Orders** | `0` | **`0`** | `PO-2026-001` reached `RECEIVED` |
| **Pending Customer Orders** | `0` | **`0`** | `ORD-2026-001` reserved & dispatched |
| **Dispatched Orders** | `0` | **`0`** | `SHP-2026-001` completed (`Delivered`) |
| **Open Operational Alerts** | `0` | **`0`** | No SKU below reorder threshold yet |

---

## 8. Understanding Key Warehouse Terms (Beginner Glossary)

| Term | Simple Meaning |
| :--- | :--- |
| **SKU (Stock Keeping Unit)** | Unique product code used everywhere so staff never confuse two items (e.g., `SKU-CON-001`). |
| **UoM (Unit of Measure)** | How the item is counted — e.g., `BAG`, `ROLL`, `UNIT`, `BOX`, `KG`, `PCS`. |
| **Reorder Level** | Minimum safe stock threshold. Once `Available <= Reorder Level`, the item hits the **Low-Stock Watchlist** and triggers an alert. |
| **Supplier vs Manufacturer** | **Manufacturer** makes the product (e.g., Bosch, INSEE). **Supplier** sells it to you and sends the invoice. Sometimes they are the same (direct factory purchase). |
| **PO (Purchase Order)** | Official buying document sent to a supplier requesting items, quantities, prices, and delivery date. |
| **GRN (Goods Received Note)** | Proof that physical goods actually arrived at the warehouse dock in acceptable condition. Triggers **Stock In**. |
| **Partial Receipt** | Receiving only part of a PO (e.g., 300 of 500 ordered bags arrive today; 200 stay `REMAINING`). |
| **3-Way Matching** | Finance control comparing **PO + GRN + Supplier Invoice** before paying a vendor. |
| **On Hand vs Reserved vs Available** | **On Hand** = physically inside the warehouse. **Reserved** = locked for pending customer orders. **Available** = `On Hand - Reserved` (safe to sell). |
| **Segregation of Duties** | Security rule preventing one person from both creating/submitting and approving the same financial transaction (like a PO). |
| **KPI Snapshot** | Frozen historical copy of live dashboard numbers for reporting and trends. |
| **`X-Correlation-Id`** | Unique request trace ID printed in responses/banners to track one user action across multiple microservices. |

---

## 9. Kafka Resilience & REST Fallback (P2 Hardening)

In distributed microservice architectures, a slow or stopped message broker (Kafka) can accidentally **freeze** user API requests if producer timeouts are left at default values (often 60 seconds).

During **P2 Hardening** (branch `p2-hardening` merged into `main`), SCWMS added **fail-fast Kafka producer settings** plus **REST fallback**:

```yaml
# Key fail-fast Kafka producer timeout configuration
max.block.ms: 3000
request.timeout.ms: 3000
delivery.timeout.ms: 5000
```

- **Result:** Requests fail fast within seconds instead of hanging for a minute if Kafka is unreachable, and fall back gracefully to synchronous REST communication.
- **Verified E2E Smoke Test Result (with Kafka stopped):** **`29/30 PASS`** via REST fallback.

---

## 10. Frontend Polish, UX & Completed QA Checklist

All items on the **`scwms-web` Final QA Checklist** passed:

- [x] **Shell & Auth:** Clean sidebar navigation (no noisy `'Live'` badges) with smooth hover states.
- [x] **Shell & Auth:** Keycloak login & `401` session-expired warning banner works properly.
- [x] **Dashboards & Tables:** `OverviewDashboard` KPI cards feature hover elevation & skeleton shimmer loading states.
- [x] **Dashboards & Tables:** `FeedbackBanner` with copyable **`X-Correlation-Id`** across Overview and all 5 operational consoles.
- [x] **Dashboards & Tables:** Data tables support sticky headers & horizontal scroll on narrow viewports (`<768px`).
- [x] **Actions & Modals:** PO detail view renders `PoStatusStepper` (`1. DRAFT → 2. SUBMITTED → 3. APPROVED → 4. RECEIVED`) and Cancel opens custom `ConfirmModal` (`Esc` + backdrop close).
- [x] **Actions & Modals:** Fulfilment Order Cancel opens custom `ConfirmModal` (zero ugly native browser `alert()` / `confirm()` popups).

---

## 11. Screenshots Showcase

Save your walkthrough screenshots inside `docs/screenshots/` using these exact filenames to light up this gallery automatically on GitHub:

### 1. Live Supply Chain Overview (`705,000.00` Stock Value)
![Live Supply Chain Overview](docs/screenshots/01-overview.png)

### 2. Warehouses & Inventory (`WH-CMB-01` & Catalog Items)
![Warehouses and Stock](docs/screenshots/02-warehouses-stock.png)

### 3. Procurement & PO Lifecycle (`PO-2026-001` Stepper)
![Procurement PO Lifecycle](docs/screenshots/03-procurement-po.png)

### 4. Fulfilment & Shipment Tracking (`ORD-2026-001` / `SHP-2026-001`)
![Fulfilment and Shipments](docs/screenshots/04-fulfilment.png)

### 5. Analytics, Alerts & KPI Snapshots (`Daily Close 2026-12-23`)
![Analytics and KPI Snapshots](docs/screenshots/05-analytics-alerts.png)

### 6. Notifications & Event Log (`ORDER_DISPATCHED`)
![Notifications Event Log](docs/screenshots/06-notifications.png)

---

## 12. Project Structure

High-level repository layout (`D:\PROJECT\WareHouse_MS`):

```text
WareHouse_MS/
├── web/                        # Next.js 16.5.3 Staff Operations Console (OIDC client: scwms-web)
├── services/                   # 6 Spring Boot microservices (API Gateway + 5 domain services)
├── libs/                       # Shared libraries/modules
├── infra/                      # Docker Compose & local infrastructure configuration
├── scripts/                    # Helper & E2E smoke test scripts (e.g., smoke-test-e2e.ps1)
├── docs/
│   └── screenshots/            # Portfolio & README walkthrough screenshots (01–06)
├── .github/                    # GitHub configuration / workflows
├── .env.example                # Environment variable template (keep real .env out of Git)
├── pom.xml / mvnw / mvnw.cmd   # Maven multi-module build
├── LICENSE                     # Project license
└── README.md                   # Complete architecture & operations guide
```

---

## 13. Getting Started Locally (Docker Compose)

### Prerequisites
- **Docker Desktop** (with Compose v2 enabled and enough RAM allocated for Keycloak, PostgreSQL, Kafka, Valkey, 6 Spring Boot services, and Next.js)
- **Git**
- **Windows PowerShell 5.1+** (or Bash / macOS / Linux terminal)

### Run the Full Stack

1. **Clone the repository** using the URL from GitHub's **`<> Code`** button and enter the project folder:
   ```powershell
   git clone <repository-url>
   cd WareHouse_MS
   ```

2. **Configure environment variables:**
   Copy `.env.example` to `.env` and fill in your local values (never commit `.env`).

3. **Start all services using the `full` Docker Compose profile** *(run from `infra/` or pass `-f infra/<compose-file>.yml`)*:
   ```powershell
   docker compose --profile full up --build -d
   ```

4. **Verify running containers:**
   ```powershell
   docker compose --profile full ps
   ```

5. **Open the apps:**
   - **SCWMS Staff Console (`web/` — OIDC client `scwms-web`):** Open the configured frontend port shown in `docker compose ps` (typically `http://localhost:3000`).
   - **API Gateway:** `http://localhost:8080`

6. **Sign in via Keycloak:**
   - Use the configured admin/staff account from your local Keycloak realm setup.

7. **Follow the 6-step operations walkthrough** in [Section 6](#6-how-the-whole-system-works-cycle--job-roles) to populate fresh data from scratch.

---

## 14. Safe Database Cleanup & Showcase Reset

When clearing old test records before a clean demo or portfolio recording, **never drop tables or wipe Keycloak / Flyway history**:

1. **Truncate only application business tables** inside the 5 domain PostgreSQL databases (`scwms_procurement`, `scwms_inventory`, `scwms_fulfilment`, `scwms_analytics`, `scwms_notification`):
   ```sql
   -- Example pattern (run inside each app database with actual table names):
   TRUNCATE TABLE <app_tables_only> RESTART IDENTITY CASCADE;
   ```
   - **Keep untouched:** `flyway_schema_history` (so Flyway migrations stay intact).
   - **Keep untouched:** `postgres` and `keycloak` databases (so realms, clients like `scwms-web`, roles, and user accounts remain intact).
2. **Flush Valkey cache** so old KPIs or stock counts do not appear from cache.
3. **Refresh `Overview`** — every KPI card will cleanly return to **`0`**.

---

## 15. Security & Role-Based Access Control (RBAC)

- **OIDC Flow:** Frontend authenticates users via Keycloak (`scwms-web` client) and attaches Bearer tokens containing audience **`aud: scwms-api`**.
- **Role-Gated UI Badges:** Each module surfaces exact capabilities dynamically based on the logged-in user's roles (`ADMIN`, `Master Data: Write`, `Movements: Write`, `PO Write`, `Approve / Cancel`, `GRN Receive`, `Create / Cancel`, `Reserve / Dispatch`, `Operator Mode (Write Enabled)`, `Can Send`).
- **Session Safety:** Expired tokens display a clear `401` session-expired warning banner instead of silently failing.
- **No Hardcoded Secrets:** Keep local `.env` files (e.g., root `.env`), Keycloak client secrets, and real credentials strictly out of Git.
- **Demo Data Disclaimer:** Walkthrough emails (e.g., `@insee-demo.lk`, `@metro-demo.lk`), phone numbers, and company transactions in this guide are **showcase demo data only**.

---

## 16. Roadmap & Future Enhancements

### Completed
- [x] 5 core Spring Boot domain services + API Gateway + Next.js 16 console (`web/`)
- [x] Keycloak OIDC authentication & RBAC permission gating
- [x] Full inbound PO/GRN & outbound Reserve/Dispatch/Deliver workflows
- [x] Automated `ORDER_DISPATCHED` event notifications (simulated mode) & KPI Snapshots
- [x] P2 hardening: Kafka fail-fast timeouts + REST fallback (`29/30` smoke tests passing)
- [x] `web/` Final QA Checklist (responsive tables, `ConfirmModal`, `PoStatusStepper`, `X-Correlation-Id`)
- [x] Hierarchical `Main > Sub-Category` catalog selection (max 80 chars) for Sri Lankan construction/electrical datasets
- [x] `LKR` currency default in `web/` procurement & purchase order forms
- [x] Safe multi-DB truncate reset flow preserving Flyway & Keycloak

### Planned Next (Phase 2)
- [ ] **Returns Service:** RMA handling and reverse logistics
- [ ] **Bin Location Service:** Rack, aisle, and bin-level stock tracking
- [ ] **Barcode / QR Service:** Label generation and scanning (e.g., ZXing)
- [ ] **Live Carrier Integration:** External courier APIs and shipping label generation
- [ ] **Live Notification Delivery:** Real SMTP email / SMS gateway integration beyond simulated mode
- [ ] **Backend `LKR` Default Migration:** Add a new Flyway migration + update `procurement-service` fallback/tests from `USD` to `LKR`
- [ ] **Low-Stock Alert Demo & Expanded Catalog:** Trigger `Sync Low-Stock Alerts` and populate full multi-supplier POs across ACL, Tokyo Cement, and Melwa SKUs
- [ ] **Inter-warehouse transfers & 3-way matching screen** (`PO + GRN + Supplier Invoice`)
- [ ] **CI/CD & Cloud Infrastructure:** Automated deployment pipelines and IaC container hosting

---

## 17. Author & License

**Lojitha Heshan De Silva**  
Software Engineering Undergraduate

This repository is intended for educational, architectural showcase, and portfolio demonstration purposes. See the [LICENSE](LICENSE) file in the repository root for license details.