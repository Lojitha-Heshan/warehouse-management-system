"use client";

import { useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import { NOTIFICATION_CHANNELS } from "@/lib/constants";
import type {
  NotificationChannel,
  NotificationResponse,
  NotificationSeverity,
  SendNotificationRequest,
} from "@/types/notification";

interface SendNotificationFormProps {
  onSent: (notification: NotificationResponse, correlationId: string) => void;
  onCancel: () => void;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
}

const CHANNEL_LABELS: Record<NotificationChannel, string> = {
  IN_APP: "IN_APP (System / In-App)",
  EMAIL: "EMAIL",
  SMS: "SMS",
  WEBHOOK: "WEBHOOK",
};

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function SendNotificationForm({ onSent, onCancel, onFeedback }: SendNotificationFormProps) {
  const [channel, setChannel] = useState<NotificationChannel>("IN_APP");
  const [severity, setSeverity] = useState<NotificationSeverity>("INFO");
  const [eventType, setEventType] = useState("MANUAL_NOTICE");
  const [recipient, setRecipient] = useState("");
  const [sourceService, setSourceService] = useState("scwms-web");
  const [referenceKey, setReferenceKey] = useState("");
  const [idempotencyKey, setIdempotencyKey] = useState("");
  const [subject, setSubject] = useState("");
  const [body, setBody] = useState("");
  const [sending, setSending] = useState(false);

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const payload: SendNotificationRequest = {
      channel,
      severity,
      eventType: eventType.trim(),
      recipient: recipient.trim(),
      subject: subject.trim(),
      body: body.trim(),
      sourceService: sourceService.trim(),
      referenceKey: referenceKey.trim() || undefined,
      idempotencyKey: idempotencyKey.trim() || undefined,
    };

    if (
        !payload.eventType ||
        !payload.recipient ||
        !payload.subject ||
        !payload.body ||
        !payload.sourceService
    ) {
      onFeedback("danger", "Event type, recipient, source service, subject, and body are required.");
      return;
    }

    const correlationId = crypto.randomUUID();
    setSending(true);
    try {
      const created = await apiFetch<NotificationResponse>("/api/notifications", {
        method: "POST",
        body: payload,
        correlationId,
      });
      onSent(created, correlationId);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to send notification."), correlationId);
    } finally {
      setSending(false);
    }
  }

  return (
      <section className="card" aria-label="Send notification">
        <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
          <div>
            <h3>Send Notification</h3>
            <p>Dispatch a manual message through notification-service (simulated mode by default).</p>
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={onCancel}>Cancel</button>
        </div>

        <form onSubmit={(e) => void handleSubmit(e)}>
          <div className="form-grid">
            <div className="field-col">
              <label htmlFor="ntf-channel" className="field-label">Channel</label>
              <select
                  id="ntf-channel"
                  className="select-input"
                  value={channel}
                  onChange={(e) => setChannel(e.target.value as NotificationChannel)}
                  disabled={sending}
              >
                {NOTIFICATION_CHANNELS.map((ch) => (
                    <option key={ch} value={ch}>
                      {CHANNEL_LABELS[ch]}
                    </option>
                ))}
              </select>
            </div>
            <div className="field-col">
              <label htmlFor="ntf-severity" className="field-label">Severity</label>
              <select id="ntf-severity" className="select-input" value={severity} onChange={(e) => setSeverity(e.target.value as NotificationSeverity)} disabled={sending}>
                <option value="INFO">INFO</option>
                <option value="WARNING">WARNING</option>
                <option value="CRITICAL">CRITICAL</option>
              </select>
            </div>
            <div className="field-col">
              <label htmlFor="ntf-event" className="field-label">Event Type (max 60)</label>
              <input id="ntf-event" type="text" className="text-input mono" maxLength={60} placeholder="e.g. LOW_STOCK_ALERT" value={eventType} onChange={(e) => setEventType(e.target.value)} disabled={sending} required />
            </div>
            <div className="field-col">
              <label htmlFor="ntf-recipient" className="field-label">Recipient (max 160)</label>
              <input id="ntf-recipient" type="text" className="text-input" maxLength={160} placeholder="e.g. ops@scwms.local" value={recipient} onChange={(e) => setRecipient(e.target.value)} disabled={sending} required />
            </div>
            <div className="field-col">
              <label htmlFor="ntf-source" className="field-label">Source Service (max 60)</label>
              <input id="ntf-source" type="text" className="text-input mono" maxLength={60} placeholder="e.g. scwms-web" value={sourceService} onChange={(e) => setSourceService(e.target.value)} disabled={sending} required />
            </div>
            <div className="field-col">
              <label htmlFor="ntf-ref" className="field-label">Reference Key (optional)</label>
              <input id="ntf-ref" type="text" className="text-input mono" maxLength={120} placeholder="e.g. PO-2026-001" value={referenceKey} onChange={(e) => setReferenceKey(e.target.value)} disabled={sending} />
            </div>
            <div className="field-col">
              <label htmlFor="ntf-idem" className="field-label">Idempotency Key (optional)</label>
              <input id="ntf-idem" type="text" className="text-input mono" maxLength={160} placeholder="Unique dedup key" value={idempotencyKey} onChange={(e) => setIdempotencyKey(e.target.value)} disabled={sending} />
            </div>
            <div className="field-col field-span-2">
              <label htmlFor="ntf-subject" className="field-label">Subject (max 200)</label>
              <input id="ntf-subject" type="text" className="text-input" maxLength={200} placeholder="Notification subject line" value={subject} onChange={(e) => setSubject(e.target.value)} disabled={sending} required />
            </div>
            <div className="field-col field-span-all">
              <label htmlFor="ntf-body" className="field-label">Body (max 2000)</label>
              <textarea id="ntf-body" className="text-input notif-textarea" maxLength={2000} placeholder="Enter notification message..." value={body} onChange={(e) => setBody(e.target.value)} disabled={sending} required />
            </div>
          </div>

          <div className="form-actions">
            <button type="submit" className="btn btn-primary" disabled={sending}>
              {sending ? "Sending..." : "Send Notification"}
            </button>
          </div>
        </form>
      </section>
  );
}