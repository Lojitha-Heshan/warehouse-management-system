"use client";

import Link from "next/link";
import { useCallback, useEffect, useMemo, useState } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { SupplyChainOverviewResponse } from "@/types/analytics";
import { useAuth } from "./AuthProvider";

const ANALYTICS_OPERATOR_ROLES = new Set([
  "ADMIN",
  "WAREHOUSE_MANAGER",
  "ANALYST",
]);

function formatInt(value: number): string {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(
    value
  );
}

function formatDecimal(value: number | string): string {
  const num = Number(value);
  if (Number.isNaN(num)) return String(value);
  return new Intl.NumberFormat(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(num);
}

function formatTimestamp(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "medium",
  }).format(date);
}

export function OverviewDashboard() {
  const { user } = useAuth();
  const [data, setData] = useState<SupplyChainOverviewResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<{
    title: string;
    detail: string;
    correlationId: string;
  } | null>(null);
  const [lastCorrelationId, setLastCorrelationId] = useState<string>("");
  const [searchQuery, setSearchQuery] = useState("");

  const canManageAnalytics = Boolean(
    user?.roles.some((role) => ANALYTICS_OPERATOR_ROLES.has(role))
  );

  const loadOverview = useCallback(
    async (isManualRefresh: boolean, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      if (isManualRefresh) {
        setRefreshing(true);
      } else {
        setLoading(true);
      }
      setError(null);

      try {
        const overview = await apiFetch<SupplyChainOverviewResponse>(
          "/api/analytics/overview",
          { correlationId, signal }
        );
        setData(overview);
        setLastCorrelationId(correlationId);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") {
          return;
        }
        if (err instanceof ApiError) {
          setError({
            title: `API Error (HTTP ${err.status})`,
            detail: err.message || err.body || "Failed to load overview KPIs.",
            correlationId,
          });
        } else {
          setError({
            title: "Network / Gateway Error",
            detail:
              err instanceof Error
                ? err.message
                : "Could not reach API Gateway.",
            correlationId,
          });
        }
      } finally {
        if (!signal?.aborted) {
          setLoading(false);
          setRefreshing(false);
        }
      }
    },
    []
  );

  useEffect(() => {
    const controller = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const overview = await apiFetch<SupplyChainOverviewResponse>(
          "/api/analytics/overview",
          { correlationId, signal: controller.signal }
        );
        if (!controller.signal.aborted) {
          setData(overview);
          setLastCorrelationId(correlationId);
        }
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") {
          return;
        }
        if (err instanceof ApiError) {
          setError({
            title: `API Error (HTTP ${err.status})`,
            detail: err.message || err.body || "Failed to load overview KPIs.",
            correlationId,
          });
        } else {
          setError({
            title: "Network / Gateway Error",
            detail:
              err instanceof Error
                ? err.message
                : "Could not reach API Gateway.",
            correlationId,
          });
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
          setRefreshing(false);
        }
      }
    })();
    return () => {
      controller.abort();
    };
  }, []);

  const filteredLowStock = useMemo(() => {
    const items = data?.lowStockItems ?? [];
    const q = searchQuery.trim().toLowerCase();
    if (!q) return items;
    return items.filter(
      (item) =>
        item.sku.toLowerCase().includes(q) ||
        item.itemName.toLowerCase().includes(q) ||
        item.warehouseCode.toLowerCase().includes(q)
    );
  }, [data, searchQuery]);

  const kpiCards = data
    ? [
        {
          label: "Total Warehouses",
          value: formatInt(data.totalWarehouses),
          hint: "Active warehouse locations",
          tone: "normal" as const,
        },
        {
          label: "Active SKUs",
          value: formatInt(data.activeSkus),
          hint: "Catalog items tracked",
          tone: "normal" as const,
        },
        {
          label: "Low Stock Items",
          value: formatInt(data.lowStockCount),
          hint: "At or below reorder level",
          tone: data.lowStockCount > 0 ? ("warn" as const) : ("normal" as const),
        },
        {
          label: "Total Stock Value",
          value: formatDecimal(data.totalStockValue),
          hint: "Aggregate inventory valuation",
          tone: "normal" as const,
        },
        {
          label: "Open Purchase Orders",
          value: formatInt(data.openPurchaseOrders),
          hint: "Inbound procurement pipeline",
          tone: "normal" as const,
        },
        {
          label: "Pending Customer Orders",
          value: formatInt(data.pendingCustomerOrders),
          hint: "Awaiting reservation or dispatch",
          tone: "normal" as const,
        },
        {
          label: "Dispatched Orders",
          value: formatInt(data.dispatchedOrders),
          hint: "Shipped customer orders",
          tone: "normal" as const,
        },
        {
          label: "Open Operational Alerts",
          value: formatInt(data.openOperationalAlerts),
          hint: "Unacknowledged alerts",
          tone:
            data.openOperationalAlerts > 0
              ? ("danger" as const)
              : ("normal" as const),
        },
      ]
    : [];

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Live Supply Chain Overview</h2>
          <p className="page-subtitle">
            Real-time metrics fetched from{" "}
            <span className="mono">/api/analytics/overview</span>
            {data?.generatedAt
              ? ` | Generated ${formatTimestamp(data.generatedAt)}`
              : ""}
          </p>
        </div>

        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            disabled={loading || refreshing}
            onClick={() => void loadOverview(true)}
          >
            {refreshing ? "Refreshing..." : "Refresh KPIs"}
          </button>
        </div>
      </div>

      {user && (
        <section className="card session-strip" aria-label="Session verification">
          <div className="session-badges">
            {user.roles.length > 0 ? (
              user.roles.map((role) => (
                <span key={role} className="pill">
                  {role}
                </span>
              ))
            ) : (
              <span className="pill pill-warn">No staff roles</span>
            )}
            <span
              className={`pill ${user.hasApiAudience ? "pill-ok" : "pill-warn"}`}
            >
              {user.hasApiAudience ? "aud: scwms-api" : "Missing aud: scwms-api"}
            </span>
            <span
              className={`pill ${
                canManageAnalytics ? "pill-ok" : "pill-neutral"
              }`}
            >
              {canManageAnalytics
                ? "Snapshot & Alert Actions Enabled"
                : "Read-only Analytics Access"}
            </span>
          </div>
          {lastCorrelationId && (
            <span className="mono" style={{ fontSize: "0.72rem", color: "var(--muted)" }}>
              X-Correlation-Id: {lastCorrelationId}
            </span>
          )}
        </section>
      )}

      {error && (
        <div className="banner banner-danger" role="alert">
          <div>
            <strong>{error.title}:</strong> {error.detail}
            <div className="mono" style={{ fontSize: "0.72rem", marginTop: "0.2rem" }}>
              X-Correlation-Id: {error.correlationId}
            </div>
          </div>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => void loadOverview(true)}
          >
            Retry
          </button>
        </div>
      )}

      {data && data.degradedServices.length > 0 && (
        <div className="banner banner-warn" role="status">
          <div>
            <strong>Degraded upstream services:</strong>{" "}
            <span className="mono">{data.degradedServices.join(", ")}</span>.
            Some KPI figures may be incomplete.
          </div>
        </div>
      )}

      <section className="kpi-grid" aria-label="Supply chain KPIs">
        {loading && !data
          ? Array.from({ length: 8 }).map((_, idx) => (
              <article key={idx} className="card kpi-card">
                <div className="kpi-label">Loading metric...</div>
                <div className="kpi-skeleton" />
                <div className="kpi-hint">&nbsp;</div>
              </article>
            ))
          : kpiCards.map((kpi) => (
              <article
                key={kpi.label}
                className={`card kpi-card ${
                  kpi.tone === "warn"
                    ? "kpi-card-warn"
                    : kpi.tone === "danger"
                    ? "kpi-card-danger"
                    : ""
                }`}
              >
                <div className="kpi-label">{kpi.label}</div>
                <div className="kpi-value">{kpi.value}</div>
                <div className="kpi-hint">{kpi.hint}</div>
              </article>
            ))}
      </section>

      <section className="card" aria-label="Low stock items">
        <div className="panel-header">
          <div>
            <h3>Low-Stock Watchlist</h3>
            <p>
              Items whose available quantity is at or below the reorder level
            </p>
          </div>
          <input
            type="search"
            className="search-input"
            placeholder="Filter by SKU, item, or warehouse..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            aria-label="Filter low-stock items"
          />
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Warehouse</th>
                <th>SKU</th>
                <th>Item Name</th>
                <th className="text-right">Available</th>
                <th className="text-right">Reorder Level</th>
                <th className="text-right">Shortfall</th>
                <th>Stock Level</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {loading && !data ? (
                <tr>
                  <td colSpan={8} className="empty-state">
                    Loading low-stock items...
                  </td>
                </tr>
              ) : filteredLowStock.length === 0 ? (
                <tr>
                  <td colSpan={8} className="empty-state">
                    {data && data.lowStockItems.length > 0
                      ? "No low-stock items match your filter."
                      : "No low-stock items reported right now."}
                  </td>
                </tr>
              ) : (
                filteredLowStock.map((item) => {
                  const shortfall = Math.max(
                    0,
                    item.reorderLevel - item.availableQty
                  );
                  const isCritical = item.availableQty <= 0;
                  const pct =
                    item.reorderLevel > 0
                      ? Math.min(
                          100,
                          Math.max(
                            0,
                            Math.round(
                              (item.availableQty / item.reorderLevel) * 100
                            )
                          )
                        )
                      : 0;

                  return (
                    <tr key={`${item.warehouseId}-${item.itemId}`}>
                      <td className="mono">{item.warehouseCode}</td>
                      <td className="mono">{item.sku}</td>
                      <td>{item.itemName}</td>
                      <td className="text-right tabular">
                        {formatInt(item.availableQty)}
                      </td>
                      <td className="text-right tabular">
                        {formatInt(item.reorderLevel)}
                      </td>
                      <td className="text-right tabular">
                        {formatInt(shortfall)}
                      </td>
                      <td>
                        <div className="stock-meter" aria-hidden="true">
                          <div
                            className={`stock-meter-fill ${
                              isCritical
                                ? "stock-meter-critical"
                                : "stock-meter-low"
                            }`}
                            style={{ width: `${pct}%` }}
                          />
                        </div>
                        <span className="tabular" style={{ fontSize: "0.75rem", color: "var(--muted)" }}>
                          {pct}%
                        </span>
                      </td>
                      <td>
                        <span
                          className={`pill ${
                            isCritical ? "pill-danger" : "pill-warn"
                          }`}
                        >
                          {isCritical ? "OUT OF STOCK" : "LOW STOCK"}
                        </span>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        <div className="footnote-row">
          <span>
            Showing{" "}
            <strong className="tabular">{filteredLowStock.length}</strong> of{" "}
            <strong className="tabular">
              {data?.lowStockItems.length ?? 0}
            </strong>{" "}
            low-stock entries
          </span>
          <span>Live data from analytics-service</span>
        </div>
      </section>

      <section className="module-links-grid" aria-label="Portal modules">
        <Link href="/analytics" className="card module-tile">
          <h3>Analytics &amp; Alerts</h3>
          <p>Snapshots, alert sync, and acknowledgements (Step 2.2)</p>
        </Link>
        <Link href="/inventory" className="card module-tile">
          <h3>Warehouses &amp; Stock</h3>
          <p>Warehouses, SKUs, stock levels, and ledger movements</p>
        </Link>
        <Link href="/procurement" className="card module-tile">
          <h3>Procurement</h3>
          <p>Suppliers, purchase orders, approvals, and receiving</p>
        </Link>
        <Link href="/fulfilment" className="card module-tile">
          <h3>Fulfilment</h3>
          <p>Customer orders, reservations, dispatch, and shipments</p>
        </Link>
      </section>
    </div>
  );
}
