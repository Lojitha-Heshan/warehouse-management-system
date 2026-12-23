"use client";
import { FeedbackBanner } from '../FeedbackBanner';

import { useState } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type {
  NotificationResponse,
  NotificationSeverity,
  NotificationStatus,
} from "@/types/notification";

interface NotificationDetailCardProps {
  notification: NotificationResponse;
  onUpdated: (notification: NotificationResponse, text: string, correlationId: string) => void;
  onClose: () => void;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
}

export function notificationStatusPill(status: NotificationStatus): string {
  if (status === "READ") return "pill-ok";
  if (status === "SENT") return "pill-info";
  if (status === "PENDING") return "pill-warn";
  return "pill-danger";
}

export function notificationSeverityPill(severity: NotificationSeverity): string {
  if (severity === "CRITICAL") return "pill-danger";
  if (severity === "WARNING") return "pill-warn";
  return "pill-neutral";
}

function fmtTime(iso: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "medium" }).format(d);
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function NotificationDetailCard({
  notification,
  onUpdated,
  onClose,
  onFeedback,
}: NotificationDetailCardProps) {
  const [marking, setMarking] = useState(false);

  async function handleMarkRead() {
    const correlationId = crypto.randomUUID();
    setMarking(true);
    try {
      const updated = await apiFetch<NotificationResponse>(`/api/notifications/${notification.id}/read`, {
        method: "PATCH",
        correlationId,
      });
      onUpdated(updated, `Marked notification ${updated.id.slice(0, 8)} as READ.`, correlationId);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to mark notification as read."), correlationId);
    } finally {
      setMarking(false);
    }
  }

  return (
    <section className="card" aria-label="Notification details">
      <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
        <div>
          <h3>
            {notification.subject}{" "}
            <span className={`pill ${notificationStatusPill(notification.status)}`}>{notification.status}</span>{" "}
            <span className={`pill ${notificationSeverityPill(notification.severity)}`}>{notification.severity}</span>
          </h3>
          <p>
            To: <strong>{notification.recipient}</strong> · Channel: <span className="mono">{notification.channel}</span> · Event: <span className="mono">{notification.eventType}</span>
          </p>
        </div>
        <div className="toolbar-group">
          {notification.status !== "READ" && (
            <button type="button" className="btn btn-primary btn-sm" disabled={marking} onClick={() => void handleMarkRead()}>
              {marking ? "Updating..." : "Mark as Read"}
            </button>
          )}
          <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>Close</button>
        </div>
      </div>

      <div className="notif-body-box" style={{ marginBottom: "1rem" }}>
        {notification.body}
      </div>

      {notification.errorMessage && (
        <div style={{ marginBottom: "1rem" }}>
          <FeedbackBanner
            variant="error"
            title="Delivery Error"
            message={notification.errorMessage}
          />
        </div>
      )}

      <div className="kv-grid" style={{ marginBottom: 0 }}>
        <div className="kv-item"><span className="kv-label">Source Service</span><span className="kv-value mono">{notification.sourceService}</span></div>
        <div className="kv-item"><span className="kv-label">Reference Key</span><span className="kv-value mono">{notification.referenceKey || "—"}</span></div>
        <div className="kv-item"><span className="kv-label">Provider Msg ID</span><span className="kv-value mono">{notification.providerMessageId || "—"}</span></div>
        <div className="kv-item"><span className="kv-label">Idempotency Key</span><span className="kv-value mono">{notification.idempotencyKey || "—"}</span></div>
        <div className="kv-item"><span className="kv-label">Created At</span><span className="kv-value tabular">{fmtTime(notification.createdAt)}</span></div>
        <div className="kv-item"><span className="kv-label">Sent At</span><span className="kv-value tabular">{fmtTime(notification.sentAt)}</span></div>
        <div className="kv-item"><span className="kv-label">Read At</span><span className="kv-value tabular">{fmtTime(notification.readAt)}</span></div>
        <div className="kv-item"><span className="kv-label">Created By</span><span className="kv-value mono">{notification.createdBy || "—"}</span></div>
      </div>
    </section>
  );
}
