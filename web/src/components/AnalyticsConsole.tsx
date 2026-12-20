"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type {
  AlertSeverity,
  AlertStatus,
  CaptureSnapshotRequest,
  KpiSnapshotResponse,
  OperationalAlertResponse,
} from "@/types/analytics";
import type { PageResponse } from "@/types/common";
import { useAuth } from "./AuthProvider";

type ActiveTab = "alerts" | "snapshots";

const OPERATOR_ROLES = new Set(["ADMIN", "WAREHOUSE_MANAGER", "ANALYST"]);
const PAGE_SIZE = 10;

interface Feedback {
  tone: "ok" | "danger";
  text: string;
  correlationId?: string;
}

function formatInt(value: number): string {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value);
}

function formatDecimal(value: number | string): string {
  const num = Number(value);
  if (Number.isNaN(num)) return String(value);
  return new Intl.NumberFormat(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(num);
}

function formatTime(iso: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(d);
}

function severityPill(sev: AlertSeverity): string {
  if (sev === "CRITICAL") return "pill-danger";
  if (sev === "WARNING") return "pill-warn";
  return "pill-info";
}

function statusPill(status: AlertStatus): string {
  if (status === "RESOLVED") return "pill-ok";
  if (status === "ACKNOWLEDGED") return "pill-neutral";
  return "pill-danger";
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) {
    return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  }
  return err instanceof Error ? err.message : fallback;
}

export function AnalyticsConsole() {
  const { user } = useAuth();
  const canManage = Boolean(user?.roles.some((r) => OPERATOR_ROLES.has(r)));

  const [tab, setTab] = useState<ActiveTab>("alerts");
  const [feedback, setFeedback] = useState<Feedback | null>(null);

  // Operational Alerts state
  const [statusFilter, setStatusFilter] = useState<"" | AlertStatus>("");
  const [alertsPage, setAlertsPage] = useState(0);
  const [alertsData, setAlertsData] = useState<PageResponse<OperationalAlertResponse> | null>(null);
  const [alertsManualLoading, setAlertsLoading] = useState(false);
  const [alertsLoadedKey, setAlertsLoadedKey] = useState("");
  const alertsKey = `${alertsPage}|${statusFilter}`;
  const alertsLoading = alertsManualLoading || alertsLoadedKey !== alertsKey;
  const [syncingAlerts, setSyncingAlerts] = useState(false);
  const [ackingId, setAckingId] = useState<string | null>(null);

  // KPI Snapshots state
  const [snapshotsPage, setSnapshotsPage] = useState(0);
  const [snapshotsData, setSnapshotsData] = useState<PageResponse<KpiSnapshotResponse> | null>(null);
  const [snapshotsManualLoading, setSnapshotsLoading] = useState(false);
  const [snapshotsLoadedKey, setSnapshotsLoadedKey] = useState("");
  const snapshotsKey = `${snapshotsPage}`;
  const snapshotsLoading = snapshotsManualLoading || snapshotsLoadedKey !== snapshotsKey;
  const [snapshotLabel, setSnapshotLabel] = useState("");
  const [capturing, setCapturing] = useState(false);

  const loadAlerts = useCallback(
    async (page: number, status: "" | AlertStatus, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setAlertsLoading(true);
      try {
        const res = await apiFetch<PageResponse<OperationalAlertResponse>>("/api/analytics/alerts", {
          params: { page, size: PAGE_SIZE, status: status || undefined },
          correlationId,
          signal,
        });
        setAlertsData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        setFeedback({ tone: "danger", text: extractError(err, "Failed to load alerts."), correlationId });
      } finally {
        if (!signal?.aborted) setAlertsLoading(false);
      }
    },
    []
  );

  const loadSnapshots = useCallback(async (page: number, signal?: AbortSignal) => {
    const correlationId = crypto.randomUUID();
    setSnapshotsLoading(true);
    try {
      const res = await apiFetch<PageResponse<KpiSnapshotResponse>>("/api/analytics/snapshots", {
        params: { page, size: PAGE_SIZE },
        correlationId,
        signal,
      });
      setSnapshotsData(res);
    } catch (err: unknown) {
      if (err instanceof Error && err.name === "AbortError") return;
      setFeedback({ tone: "danger", text: extractError(err, "Failed to load KPI snapshots."), correlationId });
    } finally {
      if (!signal?.aborted) setSnapshotsLoading(false);
    }
  }, []);

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const res = await apiFetch<PageResponse<OperationalAlertResponse>>("/api/analytics/alerts", {
          params: { page: alertsPage, size: PAGE_SIZE, status: statusFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setAlertsData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        setFeedback({ tone: "danger", text: extractError(err, "Failed to load alerts."), correlationId });
      } finally {
        if (!ctrl.signal.aborted) setAlertsLoadedKey(alertsKey);
      }
    })();
    return () => ctrl.abort();
  }, [alertsPage, statusFilter, alertsKey]);

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const res = await apiFetch<PageResponse<KpiSnapshotResponse>>("/api/analytics/snapshots", {
          params: { page: snapshotsPage, size: PAGE_SIZE },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setSnapshotsData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        setFeedback({ tone: "danger", text: extractError(err, "Failed to load KPI snapshots."), correlationId });
      } finally {
        if (!ctrl.signal.aborted) setSnapshotsLoadedKey(snapshotsKey);
      }
    })();
    return () => ctrl.abort();
  }, [snapshotsPage, snapshotsKey]);

  async function handleSyncAlerts() {
    const correlationId = crypto.randomUUID();
    setSyncingAlerts(true);
    setFeedback(null);
    try {
      const synced = await apiFetch<OperationalAlertResponse[]>("/api/analytics/alerts/sync", {
        method: "POST",
        correlationId,
      });
      setFeedback({
        tone: "ok",
        text: `Low-stock alert sync completed (${synced.length} alert${synced.length === 1 ? "" : "s"} returned).`,
        correlationId,
      });
      if (alertsPage !== 0) {
        setAlertsPage(0);
      } else {
        await loadAlerts(0, statusFilter);
      }
    } catch (err: unknown) {
      setFeedback({ tone: "danger", text: extractError(err, "Failed to sync low-stock alerts."), correlationId });
    } finally {
      setSyncingAlerts(false);
    }
  }

  async function handleAcknowledge(id: string) {
    const correlationId = crypto.randomUUID();
    setAckingId(id);
    setFeedback(null);
    try {
      await apiFetch<OperationalAlertResponse>(`/api/analytics/alerts/${id}/acknowledge`, {
        method: "PATCH",
        correlationId,
      });
      setFeedback({ tone: "ok", text: "Operational alert acknowledged.", correlationId });
      await loadAlerts(alertsPage, statusFilter);
    } catch (err: unknown) {
      setFeedback({ tone: "danger", text: extractError(err, "Failed to acknowledge alert."), correlationId });
    } finally {
      setAckingId(null);
    }
  }

  async function handleCaptureSnapshot(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const label = snapshotLabel.trim();
    if (!label) {
      setFeedback({ tone: "danger", text: "Snapshot label is required." });
      return;
    }
    const correlationId = crypto.randomUUID();
    setCapturing(true);
    setFeedback(null);
    try {
      const payload: CaptureSnapshotRequest = { snapshotLabel: label };
      const created = await apiFetch<KpiSnapshotResponse>("/api/analytics/snapshots", {
        method: "POST",
        body: payload,
        correlationId,
      });
      setSnapshotLabel("");
      setFeedback({
        tone: "ok",
        text: `Captured snapshot "${created.snapshotLabel}" at ${formatTime(created.capturedAt)}.`,
        correlationId,
      });
      if (snapshotsPage !== 0) {
        setSnapshotsPage(0);
      } else {
        await loadSnapshots(0);
      }
    } catch (err: unknown) {
      setFeedback({ tone: "danger", text: extractError(err, "Failed to capture KPI snapshot."), correlationId });
    } finally {
      setCapturing(false);
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Analytics, Snapshots &amp; Alerts</h2>
          <p className="page-subtitle">
            Manage operational alerts and historical KPI snapshots via{" "}
            <span className="mono">/api/analytics</span>
          </p>
        </div>
        <span className={`pill ${canManage ? "pill-ok" : "pill-neutral"}`}>
          {canManage ? "Operator Mode (Write Enabled)" : "Read-only Access"}
        </span>
      </div>

      <div className="tabs" role="tablist" aria-label="Analytics views">
        <button
          type="button"
          role="tab"
          aria-selected={tab === "alerts"}
          className={`tab-btn ${tab === "alerts" ? "tab-btn-active" : ""}`}
          onClick={() => setTab("alerts")}
        >
          Operational Alerts
          {alertsData ? ` (${formatInt(alertsData.totalElements)})` : ""}
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "snapshots"}
          className={`tab-btn ${tab === "snapshots" ? "tab-btn-active" : ""}`}
          onClick={() => setTab("snapshots")}
        >
          KPI Snapshots
          {snapshotsData ? ` (${formatInt(snapshotsData.totalElements)})` : ""}
        </button>
      </div>

      {feedback && (
        <div
          className={`banner ${feedback.tone === "ok" ? "banner-ok" : "banner-danger"}`}
          role={feedback.tone === "danger" ? "alert" : "status"}
        >
          <div>
            <strong>{feedback.tone === "ok" ? "Success:" : "Error:"}</strong> {feedback.text}
            {feedback.correlationId && (
              <div className="mono" style={{ fontSize: "0.72rem", marginTop: "0.2rem" }}>
                X-Correlation-Id: {feedback.correlationId}
              </div>
            )}
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setFeedback(null)}>
            Dismiss
          </button>
        </div>
      )}

      {tab === "alerts" && (
        <section className="card" aria-label="Operational alerts">
          <div className="panel-header">
            <div>
              <h3>Operational Alerts</h3>
              <p>Filter by status, sync fresh low-stock alerts, and acknowledge open items.</p>
            </div>
            <div className="toolbar-group">
              <select
                className="select-input"
                aria-label="Filter alerts by status"
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value as "" | AlertStatus);
                  setAlertsPage(0);
                }}
              >
                <option value="">All Statuses</option>
                <option value="OPEN">OPEN</option>
                <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
                <option value="RESOLVED">RESOLVED</option>
              </select>
              <button
                type="button"
                className="btn btn-secondary"
                disabled={alertsLoading}
                onClick={() => void loadAlerts(alertsPage, statusFilter)}
              >
                Refresh
              </button>
              {canManage && (
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={syncingAlerts}
                  onClick={() => void handleSyncAlerts()}
                >
                  {syncingAlerts ? "Syncing..." : "Sync Low-Stock Alerts"}
                </button>
              )}
            </div>
          </div>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Severity</th>
                  <th>Status</th>
                  <th>Alert</th>
                  <th>Source / Ref</th>
                  <th>Created</th>
                  <th>Acknowledged</th>
                  <th className="text-right">Action</th>
                </tr>
              </thead>
              <tbody>
                {alertsLoading && !alertsData ? (
                  <tr>
                    <td colSpan={7} className="empty-state">Loading operational alerts...</td>
                  </tr>
                ) : !alertsData || alertsData.items.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="empty-state">No operational alerts found for this filter.</td>
                  </tr>
                ) : (
                  alertsData.items.map((alert) => (
                    <tr key={alert.id}>
                      <td><span className={`pill ${severityPill(alert.severity)}`}>{alert.severity}</span></td>
                      <td><span className={`pill ${statusPill(alert.status)}`}>{alert.status}</span></td>
                      <td>
                        <strong>{alert.title}</strong>
                        <div className="alert-message">{alert.message}</div>
                      </td>
                      <td>
                        <div className="mono">{alert.sourceService}</div>
                        <div className="mono" style={{ fontSize: "0.72rem", color: "var(--muted)" }}>
                          {alert.referenceKey}
                        </div>
                      </td>
                      <td className="tabular">{formatTime(alert.createdAt)}</td>
                      <td>
                        {alert.acknowledgedBy ? (
                          <div>
                            <div className="mono">{alert.acknowledgedBy}</div>
                            <div style={{ fontSize: "0.72rem", color: "var(--muted)" }}>
                              {formatTime(alert.acknowledgedAt)}
                            </div>
                          </div>
                        ) : (
                          <span style={{ color: "var(--muted)" }}>—</span>
                        )}
                      </td>
                      <td className="text-right">
                        {canManage && alert.status === "OPEN" ? (
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={ackingId === alert.id}
                            onClick={() => void handleAcknowledge(alert.id)}
                          >
                            {ackingId === alert.id ? "Saving..." : "Acknowledge"}
                          </button>
                        ) : (
                          <span style={{ fontSize: "0.75rem", color: "var(--muted)" }}>—</span>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>

          {alertsData && (
            <div className="pagination-bar">
              <span>
                Page <strong className="tabular">{alertsData.totalPages === 0 ? 0 : alertsData.page + 1}</strong> of{" "}
                <strong className="tabular">{alertsData.totalPages}</strong> ·{" "}
                <strong className="tabular">{formatInt(alertsData.totalElements)}</strong> total alert
                {alertsData.totalElements === 1 ? "" : "s"}
              </span>
              <div className="pagination-controls">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={alertsData.first || alertsLoading}
                  onClick={() => setAlertsPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={alertsData.last || alertsLoading}
                  onClick={() => setAlertsPage((p) => p + 1)}
                >
                  Next
                </button>
              </div>
            </div>
          )}
        </section>
      )}

      {tab === "snapshots" && (
        <div style={{ display: "flex", flexDirection: "column", gap: "1.15rem" }}>
          {canManage && (
            <section className="card" aria-label="Capture KPI snapshot">
              <div className="panel-header" style={{ marginBottom: "0.75rem" }}>
                <div>
                  <h3>Capture New KPI Snapshot</h3>
                  <p>Store a point-in-time record of current warehouses, SKUs, stock value, and order counts.</p>
                </div>
              </div>
              <form className="form-inline" onSubmit={(e) => void handleCaptureSnapshot(e)}>
                <div className="field-group">
                  <label htmlFor="snapshot-label" className="field-label">
                    Snapshot Label ({snapshotLabel.length}/100)
                  </label>
                  <input
                    id="snapshot-label"
                    type="text"
                    className="text-input"
                    maxLength={100}
                    placeholder="e.g. Daily Close 2026-12-20"
                    value={snapshotLabel}
                    onChange={(e) => setSnapshotLabel(e.target.value)}
                    disabled={capturing}
                  />
                </div>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={capturing || !snapshotLabel.trim()}
                >
                  {capturing ? "Capturing..." : "Capture Snapshot"}
                </button>
              </form>
            </section>
          )}

          <section className="card" aria-label="KPI snapshot history">
            <div className="panel-header">
              <div>
                <h3>Snapshot History</h3>
                <p>Historical supply chain KPI records stored in analytics-service.</p>
              </div>
              <button
                type="button"
                className="btn btn-secondary"
                disabled={snapshotsLoading}
                onClick={() => void loadSnapshots(snapshotsPage)}
              >
                Refresh
              </button>
            </div>

            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Label</th>
                    <th className="text-right">Warehouses</th>
                    <th className="text-right">SKUs</th>
                    <th className="text-right">Low Stock</th>
                    <th className="text-right">Stock Value</th>
                    <th className="text-right">Open POs</th>
                    <th className="text-right">Pending / Dispatched</th>
                    <th>Captured By / At</th>
                  </tr>
                </thead>
                <tbody>
                  {snapshotsLoading && !snapshotsData ? (
                    <tr>
                      <td colSpan={8} className="empty-state">Loading KPI snapshots...</td>
                    </tr>
                  ) : !snapshotsData || snapshotsData.items.length === 0 ? (
                    <tr>
                      <td colSpan={8} className="empty-state">No KPI snapshots captured yet.</td>
                    </tr>
                  ) : (
                    snapshotsData.items.map((snap) => (
                      <tr key={snap.id}>
                        <td><strong>{snap.snapshotLabel}</strong></td>
                        <td className="text-right tabular">{formatInt(snap.totalWarehouses)}</td>
                        <td className="text-right tabular">{formatInt(snap.activeSkus)}</td>
                        <td className="text-right tabular">{formatInt(snap.lowStockCount)}</td>
                        <td className="text-right tabular">{formatDecimal(snap.totalStockValue)}</td>
                        <td className="text-right tabular">{formatInt(snap.openPurchaseOrders)}</td>
                        <td className="text-right tabular">
                          {formatInt(snap.pendingCustomerOrders)} / {formatInt(snap.dispatchedOrders)}
                        </td>
                        <td>
                          <div className="mono">{snap.capturedBy}</div>
                          <div style={{ fontSize: "0.72rem", color: "var(--muted)" }}>
                            {formatTime(snap.capturedAt)}
                          </div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {snapshotsData && (
              <div className="pagination-bar">
                <span>
                  Page <strong className="tabular">{snapshotsData.totalPages === 0 ? 0 : snapshotsData.page + 1}</strong> of{" "}
                  <strong className="tabular">{snapshotsData.totalPages}</strong> ·{" "}
                  <strong className="tabular">{formatInt(snapshotsData.totalElements)}</strong> total snapshot
                  {snapshotsData.totalElements === 1 ? "" : "s"}
                </span>
                <div className="pagination-controls">
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={snapshotsData.first || snapshotsLoading}
                    onClick={() => setSnapshotsPage((p) => Math.max(0, p - 1))}
                  >
                    Previous
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={snapshotsData.last || snapshotsLoading}
                    onClick={() => setSnapshotsPage((p) => p + 1)}
                  >
                    Next
                  </button>
                </div>
              </div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
