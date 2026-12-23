"use client";
import { ConfirmModal } from '../ConfirmModal';
import { FeedbackBanner } from '../FeedbackBanner';
import React from "react";

import { useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type {
  PurchaseOrderResponse,
  PurchaseOrderStatus,
  ReceivePurchaseOrderRequest,
} from "@/types/procurement";

interface PurchaseOrderDetailCardProps {
  po: PurchaseOrderResponse;
  warehouseLabel: string;
  canWrite: boolean;
  canApprove: boolean;
  canReceive: boolean;
  onEdit: (po: PurchaseOrderResponse) => void;
  onUpdated: (po: PurchaseOrderResponse, text: string, correlationId: string) => void;
  onClose: () => void;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
}

export function poStatusPill(status: PurchaseOrderStatus): string {
  if (status === "RECEIVED") return "pill-ok";
  if (status === "APPROVED" || status === "PARTIALLY_RECEIVED") return "pill-info";
  if (status === "SUBMITTED") return "pill-warn";
  if (status === "CANCELLED") return "pill-danger";
  return "pill-neutral";
}

function money(val: number | string, currency: string): string {
  const n = Number(val);
  if (Number.isNaN(n)) return `${currency} ${val}`;
  return `${currency} ${new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(n)}`;
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}${err.code ? ` [${err.code}]` : ""}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function PurchaseOrderDetailCard({
  po,
  warehouseLabel,
  canWrite,
  canApprove,
  canReceive,
  onEdit,
  onUpdated,
  onClose,
  onFeedback,
}: PurchaseOrderDetailCardProps) {
  const [acting, setActing] = useState(false);
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);
  const [compensationAlert, setCompensationAlert] = useState<{ message: string; correlationId?: string } | null>(null);
  const [showReceive, setShowReceive] = useState(false);
  const [grnNumber, setGrnNumber] = useState("");
  const [receiveNotes, setReceiveNotes] = useState("");
  const [receiveQtys, setReceiveQtys] = useState<Record<string, string>>(() => {
    const initial: Record<string, string> = {};
    for (const line of po.lines) {
      initial[line.sku] = line.remainingQty > 0 ? String(line.remainingQty) : "0";
    }
    return initial;
  });


  const isTerminal = po.status === "RECEIVED" || po.status === "CANCELLED";
  const canSubmit = canWrite && po.status === "DRAFT";
  const canApproveNow = canApprove && po.status === "SUBMITTED";
  const canCancelNow = canApprove && !isTerminal;
  const canReceiveNow = canReceive && (po.status === "APPROVED" || po.status === "PARTIALLY_RECEIVED");

  async function runAction(action: "submit" | "approve" | "cancel", label: string) {
    // Cancel confirmation is handled by ConfirmModal
    const correlationId = crypto.randomUUID();
    setActing(true);
    try {
      const updated = await apiFetch<PurchaseOrderResponse>(`/api/purchase-orders/${po.id}/${action}`, {
        method: "POST",
        correlationId,
      });
      onUpdated(updated, `${label} ${updated.poNumber} (now ${updated.status}).`, correlationId);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.code === 'PO_RECEIVE_COMPENSATION_FAILED') { setCompensationAlert({ message: err.message || `Failed to ${action} PO.`, correlationId: err.correlationId }); } onFeedback("danger", extractError(err, `Failed to ${action} PO.`), correlationId);
    } finally {
      setActing(false);
    }
  }

  async function handleReceive(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const lines: { sku: string; receivedQty: number }[] = [];
    for (const line of po.lines) {
      if (line.remainingQty <= 0) continue;
      const raw = (receiveQtys[line.sku] ?? "0").trim();
      const qty = Number(raw);
      if (!Number.isInteger(qty) || qty < 0 || qty > line.remainingQty) {
        onFeedback("danger", `Invalid receive qty for ${line.sku}. Enter 0 to ${line.remainingQty}.`);
        return;
      }
      if (qty > 0) lines.push({ sku: line.sku, receivedQty: qty });
    }
    if (lines.length === 0) {
      onFeedback("danger", "Enter a receive quantity of at least 1 for at least one line.");
      return;
    }

    const body: ReceivePurchaseOrderRequest = {
      grnNumber: grnNumber.trim() || undefined,
      notes: receiveNotes.trim() || undefined,
      lines,
    };
    const correlationId = crypto.randomUUID();
    setActing(true);
    try {
      const updated = await apiFetch<PurchaseOrderResponse>(`/api/purchase-orders/${po.id}/receive`, {
        method: "POST",
        body,
        correlationId,
      });
      setShowReceive(false);
      onUpdated(updated, `Recorded goods receipt for ${updated.poNumber} (now ${updated.status}).`, correlationId);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.code === 'PO_RECEIVE_COMPENSATION_FAILED') { setCompensationAlert({ message: err.message || "Failed to receive purchase order.", correlationId: err.correlationId }); } onFeedback("danger", extractError(err, "Failed to receive purchase order."), correlationId);
    } finally {
      setActing(false);
    }
  }

  return (
    <section className="card" aria-label={`Purchase order ${po.poNumber}`}>
      <PoStatusStepper status={po.status} />
      {compensationAlert && (
        <div style={{ marginBottom: '12px' }}>
          <FeedbackBanner
            variant="warning"
            title="Compensation Requires Attention"
            code="PO_RECEIVE_COMPENSATION_FAILED"
            message={compensationAlert.message}
            correlationId={compensationAlert.correlationId}
            onDismiss={() => setCompensationAlert(null)}
          />
        </div>
      )}
      <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
        <div>
          <h3>
            <span className="mono">{po.poNumber}</span>{" "}
            <span className={`pill ${poStatusPill(po.status)}`}>{po.status}</span>
          </h3>
          <p>Supplier: <strong>{po.supplierName}</strong> ({po.supplierCode})</p>
        </div>
        <div className="toolbar-group">
          {canSubmit && (
            <>
              <button type="button" className="btn btn-secondary btn-sm" disabled={acting} onClick={() => onEdit(po)}>Edit Draft</button>
              <button type="button" className="btn btn-primary btn-sm" disabled={acting} onClick={() => void runAction("submit", "Submitted")}>Submit PO</button>
            </>
          )}
          {canApproveNow && (
            <button type="button" className="btn btn-primary btn-sm" disabled={acting} onClick={() => void runAction("approve", "Approved")}>Approve PO</button>
          )}
          {canReceiveNow && (
            <button type="button" className="btn btn-primary btn-sm" disabled={acting} onClick={() => setShowReceive((v) => !v)}>
              {showReceive ? "Hide GRN Form" : "Receive Goods"}
            </button>
          )}
          {canCancelNow && (
            <button type="button" className="btn btn-danger btn-sm" disabled={acting} onClick={() => setConfirmCancelOpen(true)}>Cancel PO</button>
          )}
          <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>Close</button>
        </div>
      </div>

      <div className="kv-grid">
        <div className="kv-item"><span className="kv-label">Warehouse</span><span className="kv-value">{warehouseLabel}</span></div>
        <div className="kv-item"><span className="kv-label">Total Amount</span><span className="kv-value tabular">{money(po.totalAmount, po.currency)}</span></div>
        <div className="kv-item"><span className="kv-label">Expected Delivery</span><span className="kv-value tabular">{po.expectedDeliveryDate || "—"}</span></div>
        <div className="kv-item"><span className="kv-label">Created / Approved By</span><span className="kv-value mono">{po.createdBy}{po.approvedBy ? ` / ${po.approvedBy}` : ""}</span></div>
      </div>

      {po.notes && <p className="muted-note" style={{ marginBottom: "0.75rem" }}>Notes: {po.notes}</p>}

      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>SKU</th>
              <th>Product</th>
              <th className="text-right">Ordered</th>
              <th className="text-right">Received</th>
              <th className="text-right">Remaining</th>
              <th className="text-right">Unit Price</th>
              <th className="text-right">Line Total</th>
            </tr>
          </thead>
          <tbody>
            {po.lines.length === 0 ? (
              <tr><td colSpan={7} className="empty-state">No line items returned.</td></tr>
            ) : (
              po.lines.map((line) => (
                <tr key={line.id}>
                  <td className="mono">{line.sku}</td>
                  <td>{line.productName}</td>
                  <td className="text-right tabular">{line.orderedQty}</td>
                  <td className="text-right tabular">{line.receivedQty}</td>
                  <td className="text-right tabular"><strong>{line.remainingQty}</strong></td>
                  <td className="text-right tabular">{money(line.unitPrice, po.currency)}</td>
                  <td className="text-right tabular">{money(line.lineTotal, po.currency)}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {showReceive && canReceiveNow && (
        <form onSubmit={(e) => void handleReceive(e)} className="line-editor-wrap">
          <h4 style={{ marginBottom: "0.6rem" }}>Record Goods Receipt (GRN)</h4>
          <div className="form-grid" style={{ marginBottom: "0.75rem" }}>
            <div className="field-col">
              <label htmlFor="grn-num" className="field-label">GRN Number (optional, max 64)</label>
              <input id="grn-num" type="text" className="text-input mono" maxLength={64} placeholder="e.g. GRN-2026-001" value={grnNumber} onChange={(e) => setGrnNumber(e.target.value)} disabled={acting} />
            </div>
            <div className="field-col field-span-2">
              <label htmlFor="grn-notes" className="field-label">Receipt Notes (optional, max 500)</label>
              <input id="grn-notes" type="text" className="text-input" maxLength={500} placeholder="Condition / dock notes" value={receiveNotes} onChange={(e) => setReceiveNotes(e.target.value)} disabled={acting} />
            </div>
          </div>
          {po.lines.filter((l) => l.remainingQty > 0).map((line) => (
            <div key={line.id} className="line-editor-row" style={{ gridTemplateColumns: "1fr 1.5fr 1fr" }}>
              <div className="mono">{line.sku}</div>
              <div>{line.productName} <span className="muted-note">(remaining: {line.remainingQty})</span></div>
              <input type="number" min={0} max={line.remainingQty} step={1} className="text-input tabular" aria-label={`Receive qty for ${line.sku}`} value={receiveQtys[line.sku] ?? "0"} onChange={(e) => setReceiveQtys((p) => ({ ...p, [line.sku]: e.target.value }))} disabled={acting} />
            </div>
          ))}
          <div className="form-actions">
            <button type="submit" className="btn btn-primary" disabled={acting}>{acting ? "Posting Receipt..." : "Confirm Receipt"}</button>
            <ConfirmModal
        open={confirmCancelOpen}
        title={`Cancel Purchase Order ${po.poNumber}?`}
        description="This action will mark the purchase order as CANCELLED and cannot be undone."
        confirmLabel="Cancel PO"
        cancelLabel="Keep PO"
        tone="danger"
        busy={acting}
        onCancel={() => setConfirmCancelOpen(false)}
        onConfirm={() => {
          setConfirmCancelOpen(false);
          void runAction("cancel", "Cancelled");
        }}
      />
    </div>
        </form>
      )}
    </section>
  );
}
const PO_STATUS_STEPS = ['DRAFT', 'SUBMITTED', 'APPROVED', 'RECEIVED'] as const;

function PoStatusStepper({ status }: { status?: string }) {
  const normalized = (status ?? '').toUpperCase();
  const activeIdx = PO_STATUS_STEPS.indexOf(normalized as (typeof PO_STATUS_STEPS)[number]);

  return (
    <div
      aria-label="Purchase order status"
      style={{
        display: 'flex',
        alignItems: 'center',
        gap: '8px',
        flexWrap: 'wrap',
        margin: '10px 0 14px',
      }}
    >
      {PO_STATUS_STEPS.map((step, idx) => {
        const done = activeIdx >= 0 && idx <= activeIdx;
        const current = idx === activeIdx;
        return (
          <React.Fragment key={step}>
            <span
              style={{
                padding: '4px 10px',
                borderRadius: '999px',
                fontSize: '0.78rem',
                fontWeight: current ? 700 : 500,
                border: current ? '1px solid #1d4ed8' : '1px solid var(--border-strong, #cbd5e1)',
                background: current ? '#eff6ff' : done ? '#f0fdf4' : '#f8fafc',
                color: current ? '#1d4ed8' : done ? '#166534' : '#64748b',
              }}
            >
              {idx + 1}. {step}
            </span>
            {idx < PO_STATUS_STEPS.length - 1 && (
              <span style={{ color: '#94a3b8', fontSize: '0.85rem' }}>-&gt;</span>
            )}
          </React.Fragment>
        );
      })}
    </div>
  );
}
