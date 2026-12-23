# SCWMS — Supply Chain & Warehouse Management System

[![CI](https://github.com/Lojitha-Heshan/warehouse-management-system/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Lojitha-Heshan/warehouse-management-system/actions/workflows/ci.yml)

Microservices-based Supply Chain & Warehouse Management System built with **Java 21**, **Spring Boot 3.4.3**, **Spring Cloud 2024.0.0**, **PostgreSQL 16**, and **Keycloak 26.0**.

All external traffic enters through **API Gateway** (`:8080`), which validates Keycloak JWT access tokens and routes API and OpenAPI documentation requests to five backend microservices.

## Tech Stack

- **Runtime & Build:** Java 21, Maven Wrapper (`mvnw` / `mvnw.cmd`)
- **Frameworks:** Spring Boot `3.4.3`, Spring Cloud `2024.0.0` (Gateway), Spring Security OAuth2 Resource Server
- **API Docs:** Springdoc OpenAPI `2.8.5` (centralized Swagger UI via API Gateway)
- **Core Infrastructure (Docker Compose):**
    - PostgreSQL `16-alpine` (`scwms-postgres`, port `5432`)
    - Keycloak `26.0` (`scwms-keycloak`, port `8180` -> `8080`, imports `infra/keycloak/scwms-realm.json`)
- **Optional Infrastructure (`--profile full`):**
    - Valkey `8-alpine` (`scwms-valkey`, port `6379`)
    - Apache Kafka `3.9.0` (`scwms-kafka`, port `9092`, KRaft mode)
- **Frontend (`web/` - optional Docker `--profile web` / `--profile full`):**
  - Next.js `16.5.3` (Turbopack, standalone output), TypeScript `6.0.3`, ESLint (`eslint-config-next`)
  - Container image: `node:24-alpine` (`scwms-web`, port `3000`)
  - UI/UX & reliability: shared `FeedbackBanner` (copyable `X-Correlation-Id`), `ConfirmModal` for destructive actions, `PoStatusStepper` with compensation failure alerts, `401` session-expired handler, KPI skeleton shimmer, and responsive sticky-header tables

## Services & Routes

| Module | Port | Gateway API Routes | OpenAPI Proxy |
| :--- | :---: | :--- | :--- |
| `services/api-gateway` | `8080` | Entry point (`/swagger-ui.html`, `/actuator/health`, `/actuator/info`) | — |
| `services/procurement-service` | `8081` | `/api/suppliers/**`, `/api/purchase-orders/**`, `/api/procurement/**` | `/v3/api-docs/procurement` |
| `services/warehouse-inventory-service` | `8082` | `/api/warehouses/**`, `/api/items/**`, `/api/inventory/**`, `/api/stock-movements/**` | `/v3/api-docs/inventory` |
| `services/fulfilment-service` | `8083` | `/api/orders/**`, `/api/shipments/**`, `/api/fulfilment/**` | `/v3/api-docs/fulfilment` |
| `services/analytics-service` | `8084` | `/api/analytics/**` | `/v3/api-docs/analytics` |
| `services/notification-service` | `8085` | `/api/notifications/**` | `/v3/api-docs/notification` |

**Centralized Swagger UI:** `http://localhost:8080/swagger-ui.html` (defaults to `Procurement Service`; switch specs from the top-right dropdown).

### Frontend Routes (`web/`)

| Route | Workspace |
| :--- | :--- |
| `/` | Overview dashboard |
| `/analytics` | Operational alerts & KPI snapshots |
| `/inventory` | Warehouses, catalog items, stock balances & movements |
| `/procurement` | Suppliers & purchase orders |
| `/fulfilment` | Customer orders & shipments |
| `/notifications` | Notification summary, logs & manual send |

## Repository Structure

```text
.
├── .github/workflows/           # CI workflows
├── docs/                        # ADRs, API docs, SRS, wireframes
├── infra/
│   ├── docker-compose.yml       # PostgreSQL, Keycloak, optional Valkey & Kafka
│   ├── grafana/dashboards/      # Grafana dashboard assets
│   ├── keycloak/scwms-realm.json
│   ├── postgres/init.sql
│   └── prometheus/              # Prometheus config
├── libs/common/                 # Shared library module (scwms-common)
├── scripts/
│   ├── start-services.ps1       # Start all 6 packaged JARs with .env loaded
│   ├── stop-services.ps1        # Stop tracked/listening Java service processes
│   └── smoke-test-e2e.ps1       # 30-step E2E smoke test via API Gateway
├── services/
│   ├── api-gateway/
│   ├── procurement-service/
│   ├── warehouse-inventory-service/
│   ├── fulfilment-service/
│   ├── analytics-service/
│   └── notification-service/
├── web/                         # Next.js web portal (Dockerfile, standalone config, src/)
├── .env.example                 # Environment variable template
├── mvnw / mvnw.cmd              # Maven Wrapper
└── pom.xml                      # Parent POM (scwms-parent)
```

## Configuration & Security

Copy `.env.example` to `.env` before running locally (`.env` and `logs/` are gitignored):

```powershell
Copy-Item .env.example .env
```

| Variable | Example / Default | Notes |
| :--- | :--- | :--- |
| `POSTGRES_USER` | `scwms` | Always pass `--env-file .env` to Compose |
| `POSTGRES_PASSWORD` | `scwms_dev_pass` | Local dev value; replace in non-local environments |
| `KEYCLOAK_ADMIN` | `admin` | Keycloak Admin Console username |
| `KEYCLOAK_ADMIN_PASSWORD` | `admin` | Local dev value; replace in non-local environments |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/scwms` | JWT issuer URI validated by services |
| `INTERNAL_CLIENT_ID` | `scwms-internal` | Service-to-service OAuth2 client ID |
| `INTERNAL_CLIENT_SECRET` | `scwms-internal-secret` | Used by `procurement-service` for internal calls |
| `GATEWAY_PORT` – `NOTIFICATION_PORT` | `8080` – `8085` | Reference values; defaults are set in each `application.yml` |

### Authentication Overview

- **Expected JWT audience:** `scwms-api` (`scwms.security.expected-audience`)
- **Token endpoint:** `http://localhost:8180/realms/scwms/protocol/openid-connect/token`
- **Public client (used by smoke test):** `scwms-web`
- **Internal client (service-to-service):** `scwms-internal`
- Unauthenticated calls to protected `/api/**` routes return `401 Unauthorized`.

## Quick Start (Windows PowerShell)

### 1. Start Core Infrastructure

```powershell
docker compose --env-file .env -f infra/docker-compose.yml up -d
```

To also start Valkey (`:6379`) and Kafka (`:9092`):

```powershell
docker compose --env-file .env -f infra/docker-compose.yml --profile full up -d
```

### 2. Build All Modules

```powershell
.\mvnw.cmd package -DskipTests
```

*(On Linux/macOS, use `./mvnw package -DskipTests`.)*

### 3. Start All 6 Microservices

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-services.ps1
```

- Loads `.env` into the process environment without printing secret values.
- Writes runtime logs and `service-pids.json` under `logs/` (gitignored).
- Supports `-WaitSeconds <int>` (default: `120`).
- Automatically maps legacy `SCWMS_INTERNAL_CLIENT_ID` / `SCWMS_INTERNAL_CLIENT_SECRET` if `INTERNAL_CLIENT_*` is unset.

### 4. Run the E2E Smoke Test

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test-e2e.ps1
```

Prompts securely for the Keycloak `admin` password if `-Password` and `SCWMS_ADMIN_PASSWORD` are not set.

**Supported parameters:**

| Parameter | Default | Description |
| :--- | :--- | :--- |
| `-GatewayUrl` | `http://localhost:8080` | API Gateway base URL |
| `-KeycloakTokenUrl` | `http://localhost:8180/realms/scwms/protocol/openid-connect/token` | Token endpoint |
| `-ClientId` | `scwms-web` | Keycloak client ID |
| `-Username` | `admin` | Realm username |
| `-Password` | `$env:SCWMS_ADMIN_PASSWORD` | Password (prompted if omitted) |
| `-TimeoutSec` | `20` | Per-request timeout in seconds |
| `-SkipDirectHealth` | `false` | Skip direct service health checks |

**Coverage (30 checks):**
1. Actuator health probes across all 6 services (`8080`–`8085`).
2. Centralized Swagger UI (`/swagger-ui.html`) and all 5 OpenAPI proxy endpoints.
3. Unauthenticated `401` enforcement across protected gateway routes.
4. Keycloak token acquisition (`scwms-web` / `admin`).
5. End-to-end business lifecycle:
    - Create Warehouse & Catalog Item (`warehouse-inventory-service`)
    - Create Supplier and run PO `Create -> Submit -> Approve -> Receive` (`procurement-service`)
    - Verify stock balance update (`warehouse-inventory-service`)
    - Create, Reserve, Dispatch, and Deliver Order/Shipment (`fulfilment-service`)
    - Verify low-stock listing, live Analytics Overview, KPI Snapshot capture, and Low-Stock Alert sync/acknowledge (`analytics-service`)
    - Send, summarize, list, and mark Notification as read (`notification-service`)

### 5. Start the Frontend (`web/`)

**Option A - Docker Compose (`--profile web`):**

```powershell
docker compose --env-file .env -f infra/docker-compose.yml --profile web up -d --build web
```

*(Pass `--profile full` instead of `--profile web` to include Valkey, Kafka, and `web` together. `NEXT_PUBLIC_*` values are baked at build time via Compose build `args`.)*

**Option B - Local Development:**

```powershell
Set-Location web
Copy-Item .env.example .env.local
npm ci
npm run dev
```

Frontend verification commands (inside `web/`): `npm run typecheck`, `npm run lint`, and `npm run build`.

Access the portal at `http://localhost:3000`.

Key frontend behaviors verified across consoles:
- API errors parse backend error codes and `X-Correlation-Id` with one-click copy in `FeedbackBanner`.
- `401 Unauthorized` responses trigger a global session-expired warning banner in `AppShell`.
- Purchase order and fulfilment order cancellations use accessible `ConfirmModal` dialogs (no native `window.confirm`).
- `PurchaseOrderDetailCard` renders `PoStatusStepper` and persistent `PO_RECEIVE_COMPENSATION_FAILED` alerts.

### 6. Stop Services & Infrastructure

Stop all 6 Java service processes (reads `logs/service-pids.json` and checks listening Java processes on ports `8080`–`8085`):

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\stop-services.ps1
```

Stop Docker containers (preserves database volume unless `-v` is passed):

```powershell
docker compose --profile full -f infra/docker-compose.yml down
```

## Troubleshooting

- **Missing `.env` / Compose user mismatch:** Always run `docker compose` with `--env-file .env` from the repository root so `POSTGRES_USER` matches the healthcheck (`scwms`).
- **Port already in use (`8080`–`8085`):** Run `.\scripts\stop-services.ps1` before restarting services or launching from an IDE.
- **Port already in use (`3000`):** Stop any local `npm run dev` process before starting `scwms-web` via Docker Compose.
- **Unauthenticated `401` errors:** Confirm `KEYCLOAK_ISSUER_URI` is `http://localhost:8180/realms/scwms` and `scwms-keycloak` is healthy.
- **Service startup logs:** Inspect per-service logs inside `logs/`.

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

Copyright (c) 2026 Lojitha Heshan De Silva.