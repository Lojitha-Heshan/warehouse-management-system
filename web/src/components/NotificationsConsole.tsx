"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common";
import type {
  NotificationResponse,
  NotificationStatus,
  NotificationSummaryResponse,
} from "@/types/notification";
import { useAuth } from "./AuthProvider";
import {
  NotificationDetailCard,
  notificationSeverityPill,
  notificationStatusPill,
} from "./notifications/NotificationDetailCard";
import { SendNotificationForm } from "./notifications/SendNotificationForm";

const SEND_ROLES = new Set(["ADMIN", "WAREHOUSE_MANAGER", "ANALYST"]);
const PAGE_SIZE = 10;

interface Feedback {
  tone: "ok" | "danger";
  text: string;
  correlationId?: string;
}

function fmtInt(value: number): string {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value);
}

function fmtTime(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(d);
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function NotificationsConsole() {
  const { user } = useAuth();
  const canSend = Boolean(user?.roles.some((r) => SEND_ROLES.has(r)));

  const [feedback, setFeedback] = useState<Feedback | null>(null);
  const [summary, setSummary] = useState<NotificationSummaryResponse | null>(null);

  const [statusFilter, setStatusFilter] = useState<"" | NotificationStatus>("");
  const [recipientDraft, setRecipientDraft] = useState("");
  const [appliedRecipient, setAppliedRecipient] = useState("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<NotificationResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const listKey = `${page}|${statusFilter}|${appliedRecipient}`;
  const loading = manualLoading || loadedKey !== listKey;

  const [formOpen, setFormOpen] = useState(false);
  const [selected, setSelected] = useState<NotificationResponse | null>(null);
  const [loadingDetailId, setLoadingDetailId] = useState<string | null>(null);
  const [markingId, setMarkingId] = useState<string | null>(null);

  const pushFeedback = useCallback((tone: "ok" | "danger", text: string, correlationId?: string) => {
    setFeedback({ tone, text, correlationId });
  }, []);

  const loadSummary = useCallback(async (signal?: AbortSignal) => {
    try {
      const res = await apiFetch<NotificationSummaryResponse>("/api/notifications/summary", { signal });
      setSummary(res);
    } catch (err: unknown) {
      if (err instanceof Error && err.name === "AbortError") return;
      pushFeedback("danger", extractError(err, "Failed to load notification summary."));
    }
  }, [pushFeedback]);

  const loadNotifications = useCallback(
    async (
      targetPage: number,
      targetStatus: "" | NotificationStatus,
      targetRecipient: string,
      signal?: AbortSignal
    ) => {
      const correlationId = crypto.randomUUID();
      setLoading(true);
      try {
        const res = await apiFetch<PageResponse<NotificationResponse>>("/api/notifications", {
          params: {
            page: targetPage,
            size: PAGE_SIZE,
            status: targetStatus || undefined,
            recipient: targetRecipient || undefined,
          },
          correlationId,
          signal,
        });
        setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load notifications."), correlationId);
      } finally {
        if (!signal?.aborted) setLoading(false);
      }
    },
    [pushFeedback]
  );

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      try {
        const res = await apiFetch<NotificationSummaryResponse>("/api/notifications/summary", { signal: ctrl.signal });
        if (!ctrl.signal.aborted) setSummary(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load notification summary."));
      }
    })();
    return () => ctrl.abort();
  }, [pushFeedback]);

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const res = await apiFetch<PageResponse<NotificationResponse>>("/api/notifications", {
          params: {
            page,
            size: PAGE_SIZE,
            status: statusFilter || undefined,
            recipient: appliedRecipient || undefined,
          },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load notifications."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(listKey);
      }
    })();
    return () => ctrl.abort();
  }, [page, statusFilter, appliedRecipient, listKey, pushFeedback]);

  function refreshAll() {
    void loadSummary();
    void loadNotifications(page, statusFilter, appliedRecipient);
  }

  function applyRecipientFilter(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setAppliedRecipient(recipientDraft.trim());
    setPage(0);
  }

  async function openDetail(id: string) {
    const correlationId = crypto.randomUUID();
    setLoadingDetailId(id);
    try {
      const full = await apiFetch<NotificationResponse>(`/api/notifications/${id}`, { correlationId });
      setFormOpen(false);
      setSelected(full);
    } catch (err: unknown) {
      pushFeedback("danger", extractError(err, "Failed to load notification details."), correlationId);
    } finally {
      setLoadingDetailId(null);
    }
  }

  async function markAsRead(id: string) {
    const correlationId = crypto.randomUUID();
    setMarkingId(id);
    try {
      const updated = await apiFetch<NotificationResponse>(`/api/notifications/${id}/read`, {
        method: "PATCH",
        correlationId,
      });
      if (selected?.id === id) setSelected(updated);
      pushFeedback("ok", `Marked notification ${id.slice(0, 8)} as READ.`, correlationId);
      refreshAll();
    } catch (err: unknown) {
      pushFeedback("danger", extractError(err, "Failed to mark notification as read."), correlationId);
    } finally {
      setMarkingId(null);
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Notifications &amp; Event Log</h2>
          <p className="page-subtitle">
            Inspect Kafka/API dispatch logs, delivery status, and send alerts via{" "}
            <span className="mono">/api/notifications</span>
          </p>
        </div>
        <div className="toolbar-group">
          <span className={`pill ${canSend ? "pill-ok" : "pill-neutral"}`}>
            {canSend ? "Can Send" : "Read / Mark Read"}
          </span>
          {canSend && (
            <button type="button" className="btn btn-primary" onClick={() => { setSelected(null); setFormOpen(true); }}>
              + Send Notification
            </button>
          )}
        </div>
      </div>

      {feedback && (
        <div className={`banner ${feedback.tone === "ok" ? "banner-ok" : "banner-danger"}`} role={feedback.tone === "danger" ? "alert" : "status"}>
          <div>
            <strong>{feedback.tone === "ok" ? "Success:" : "Error:"}</strong> {feedback.text}
            {feedback.correlationId && <div className="mono" style={{ fontSize: "0.72rem", marginTop: "0.2rem" }}>X-Correlation-Id: {feedback.correlationId}</div>}
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setFeedback(null)}>Dismiss</button>
        </div>
      )}

      <div className="notif-summary-grid" aria-label="Notification summary counts">
        <div className="card notif-kpi">
          <span className="notif-kpi-label">Total</span>
          <span className="notif-kpi-value tabular">{summary ? fmtInt(summary.totalNotifications) : "—"}</span>
        </div>
        <div className="card notif-kpi">
          <span className="notif-kpi-label">Pending</span>
          <span className="notif-kpi-value tabular">{summary ? fmtInt(summary.pendingCount) : "—"}</span>
        </div>
        <div className="card notif-kpi">
          <span className="notif-kpi-label">Sent</span>
          <span className="notif-kpi-value tabular">{summary ? fmtInt(summary.sentCount) : "—"}</span>
        </div>
        <div className="card notif-kpi">
          <span className="notif-kpi-label">Failed</span>
          <span className="notif-kpi-value tabular">{summary ? fmtInt(summary.failedCount) : "—"}</span>
        </div>
        <div className="card notif-kpi">
          <span className="notif-kpi-label">Read</span>
          <span className="notif-kpi-value tabular">{summary ? fmtInt(summary.readCount) : "—"}</span>
        </div>
      </div>

      <div className="stack-lg">
        {formOpen && canSend && (
          <SendNotificationForm
            onFeedback={pushFeedback}
            onCancel={() => setFormOpen(false)}
            onSent={(created, correlationId) => {
              setFormOpen(false);
              setSelected(created);
              pushFeedback("ok", `Dispatched ${created.channel} notification to ${created.recipient}.`, correlationId);
              void loadSummary();
              if (page !== 0) setPage(0);
              else void loadNotifications(page, statusFilter, appliedRecipient);
            }}
          />
        )}

        {selected && (
          <NotificationDetailCard
            notification={selected}
            onFeedback={pushFeedback}
            onClose={() => setSelected(null)}
            onUpdated={(updated, text, correlationId) => {
              setSelected(updated);
              pushFeedback("ok", text, correlationId);
              refreshAll();
            }}
          />
        )}

        <section className="card" aria-label="Notifications list">
          <div className="panel-header">
            <div>
              <h3>Notification History</h3>
              <p>Click View to inspect full message body, provider ID, or error details.</p>
            </div>
            <div className="toolbar-group">
              <form onSubmit={applyRecipientFilter} className="inline-actions">
                <input
                  type="text"
                  className="text-input"
                  aria-label="Filter by recipient"
                  placeholder="Recipient filter..."
                  value={recipientDraft}
                  onChange={(e) => setRecipientDraft(e.target.value)}
                />
                <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
                {appliedRecipient && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => { setRecipientDraft(""); setAppliedRecipient(""); setPage(0); }}
                  >
                    Clear
                  </button>
                )}
              </form>
              <select
                className="select-input"
                aria-label="Filter notifications by status"
                value={statusFilter}
                onChange={(e) => { setStatusFilter(e.target.value as "" | NotificationStatus); setPage(0); }}
              >
                <option value="">All Statuses</option>
                <option value="PENDING">PENDING</option>
                <option value="SENT">SENT</option>
                <option value="FAILED">FAILED</option>
                <option value="READ">READ</option>
              </select>
              <button type="button" className="btn btn-secondary" disabled={loading} onClick={refreshAll}>Refresh</button>
            </div>
          </div>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Channel / Event</th>
                  <th>Severity</th>
                  <th>Recipient</th>
                  <th>Subject</th>
                  <th>Created</th>
                  <th>Status</th>
                  <th className="text-right">Action</th>
                </tr>
              </thead>
              <tbody>
                {loading && !data ? (
                  <tr><td colSpan={7} className="empty-state">Loading notifications...</td></tr>
                ) : !data || data.items.length === 0 ? (
                  <tr><td colSpan={7} className="empty-state">No notifications found.</td></tr>
                ) : (
                  data.items.map((n) => (
                    <tr key={n.id}>
                      <td>
                        <div className="mono"><strong>{n.channel}</strong></div>
                        <div className="muted-note mono">{n.eventType}</div>
                      </td>
                      <td><span className={`pill ${notificationSeverityPill(n.severity)}`}>{n.severity}</span></td>
                      <td>{n.recipient}</td>
                      <td>
                        <div><strong>{n.subject}</strong></div>
                        <div className="muted-note mono">{n.sourceService}</div>
                      </td>
                      <td className="tabular">{fmtTime(n.createdAt)}</td>
                      <td><span className={`pill ${notificationStatusPill(n.status)}`}>{n.status}</span></td>
                      <td className="text-right">
                        <div className="inline-actions">
                          <button type="button" className="btn btn-secondary btn-sm" disabled={loadingDetailId === n.id} onClick={() => void openDetail(n.id)}>
                            {loadingDetailId === n.id ? "..." : "View"}
                          </button>
                          {n.status !== "READ" && (
                            <button type="button" className="btn btn-primary btn-sm" disabled={markingId === n.id} onClick={() => void markAsRead(n.id)}>
                              {markingId === n.id ? "..." : "Mark Read"}
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>

          {data && (
            <div className="pagination-bar">
              <span>
                Page <strong className="tabular">{data.totalPages === 0 ? 0 : data.page + 1}</strong> of{" "}
                <strong className="tabular">{data.totalPages}</strong> ·{" "}
                <strong className="tabular">{fmtInt(data.totalElements)}</strong> total notification{data.totalElements === 1 ? "" : "s"}
              </span>
              <div className="pagination-controls">
                <button type="button" className="btn btn-secondary btn-sm" disabled={data.first || loading} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</button>
                <button type="button" className="btn btn-secondary btn-sm" disabled={data.last || loading} onClick={() => setPage((p) => p + 1)}>Next</button>
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
