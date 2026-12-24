"use client";

import { useEffect, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import { SHIPPING_CARRIERS } from "@/lib/constants";
import type {
  CustomerOrderResponse,
  DispatchOrderRequest,
  OrderStatus,
  ShipmentResponse,
  ShipmentStatus,
  UpdateShipmentStatusRequest,
} from "@/types/fulfilment";
import { ConfirmModal } from "../ConfirmModal";

interface OrderDetailCardProps {
  order: CustomerOrderResponse;
  warehouseLabel: string;
  canCreateCancel: boolean;
  canOperate: boolean;
  onOrderUpdated: (order: CustomerOrderResponse, text: string, correlationId: string) => void;
  onDispatched: (shipment: ShipmentResponse, correlationId: string) => void;
  onShipmentUpdated: (shipment: ShipmentResponse, correlationId: string) => void;
  onClose: () => void;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
}

export function orderStatusPill(status: OrderStatus): string {
  if (status === "DELIVERED") return "pill-ok";
  if (status === "DISPATCHED" || status === "RESERVED") return "pill-info";
  if (status === "PENDING") return "pill-warn";
  if (status === "CANCELLED") return "pill-danger";
  return "pill-neutral";
}

export function shipmentStatusPill(status: ShipmentStatus): string {
  if (status === "DELIVERED") return "pill-ok";
  if (status === "IN_TRANSIT") return "pill-info";
  return "pill-warn";
}

function fmtAmount(val: number | string | null | undefined): string {
  if (val === null || val === undefined) return "—";
  const n = Number(val);
  if (Number.isNaN(n)) return String(val);
  return new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(n);
}

function fmtTime(iso: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(d);}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function OrderDetailCard({
                                  order,
                                  warehouseLabel,
                                  canCreateCancel,
                                  canOperate,
                                  onOrderUpdated,
                                  onDispatched,
                                  onShipmentUpdated,
                                  onClose,
                                  onFeedback,
                                }: OrderDetailCardProps) {
  const [acting, setActing] = useState(false);
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);
  const [showDispatch, setShowDispatch] = useState(false);
  const [shipmentNumber, setShipmentNumber] = useState("");
  const [carrier, setCarrier] = useState("");
  const [trackingNumber, setTrackingNumber] = useState("");
  const [linkedShipment, setLinkedShipment] = useState<ShipmentResponse | null>(null);

  useEffect(() => {
    if (order.status !== "DISPATCHED" && order.status !== "DELIVERED") {
      return;
    }
    const ctrl = new AbortController();
    void (async () => {
      try {
        const res = await apiFetch<ShipmentResponse>(`/api/shipments/order/${order.id}`, {
          signal: ctrl.signal,
        });
        setLinkedShipment(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        if (err instanceof ApiError && err.status === 404) {
          setLinkedShipment(null);
          return;
        }
      }
    })();
    return () => ctrl.abort();
  }, [order.id, order.status]);

  const canReserve = canOperate && order.status === "PENDING";
  const canDispatch = canOperate && order.status === "RESERVED";
  const canCancel = canCreateCancel && (order.status === "PENDING" || order.status === "RESERVED");

  async function runOrderAction(action: "reserve" | "cancel", label: string) {
    // Cancel confirmation is handled by ConfirmModal
    const correlationId = crypto.randomUUID();
    setActing(true);
    try {
      const updated = await apiFetch<CustomerOrderResponse>(`/api/orders/${order.id}/${action}`, {
        method: "POST",
        correlationId,
      });
      onOrderUpdated(updated, `${label} ${updated.orderNumber} (now ${updated.status}).`, correlationId);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, `Failed to ${action} order.`), correlationId);
    } finally {
      setActing(false);
    }
  }

  async function handleDispatch(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const body: DispatchOrderRequest = {
      shipmentNumber: shipmentNumber.trim(),
      carrier: carrier.trim(),
      trackingNumber: trackingNumber.trim(),
    };
    if (!body.shipmentNumber || !body.carrier || !body.trackingNumber) {
      onFeedback("danger", "Shipment number, carrier, and tracking number are required.");
      return;
    }
    const correlationId = crypto.randomUUID();
    setActing(true);
    try {
      const shipment = await apiFetch<ShipmentResponse>(`/api/orders/${order.id}/dispatch`, {
        method: "POST",
        body,
        correlationId,
      });
      setLinkedShipment(shipment);
      setShowDispatch(false);
      onDispatched(shipment, correlationId);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to dispatch order."), correlationId);
    } finally {
      setActing(false);
    }
  }

  async function handleShipmentStatus(nextStatus: ShipmentStatus) {
    if (!linkedShipment) return;
    const correlationId = crypto.randomUUID();
    setActing(true);
    try {
      const body: UpdateShipmentStatusRequest = { status: nextStatus };
      const updated = await apiFetch<ShipmentResponse>(`/api/shipments/${linkedShipment.id}/status`, {
        method: "PATCH",
        body,
        correlationId,
      });
      setLinkedShipment(updated);
      onShipmentUpdated(updated, correlationId);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to update shipment status."), correlationId);
    } finally {
      setActing(false);
    }
  }

  return (
      <section className="card" aria-label={`Order ${order.orderNumber}`}>
        <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
          <div>
            <h3>
              <span className="mono">{order.orderNumber}</span>{" "}
              <span className={`pill ${orderStatusPill(order.status)}`}>{order.status}</span>
            </h3>
            <p>
              Customer: <strong>{order.customerName}</strong>
              {order.customerEmail ? ` (${order.customerEmail})` : ""}
            </p>
          </div>
          <div className="toolbar-group">
            {canReserve && (
                <button type="button" className="btn btn-primary btn-sm" disabled={acting} onClick={() => void runOrderAction("reserve", "Reserved stock for")}>
                  Reserve Stock
                </button>
            )}
            {canDispatch && (
                <button type="button" className="btn btn-primary btn-sm" disabled={acting} onClick={() => setShowDispatch((v) => !v)}>
                  {showDispatch ? "Hide Dispatch Form" : "Dispatch Order"}
                </button>
            )}
            {canCancel && (
                <button type="button" className="btn btn-danger btn-sm" disabled={acting} onClick={() => setConfirmCancelOpen(true)}>
                  Cancel Order
                </button>
            )}
            <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>Close</button>
          </div>
        </div>

        <div className="kv-grid">
          <div className="kv-item"><span className="kv-label">Warehouse</span><span className="kv-value">{warehouseLabel}</span></div>
          <div className="kv-item"><span className="kv-label">Total Amount</span><span className="kv-value tabular">{fmtAmount(order.totalAmount)}</span></div>
          <div className="kv-item"><span className="kv-label">Created By</span><span className="kv-value mono">{order.createdBy}</span></div>
          <div className="kv-item"><span className="kv-label">Updated At</span><span className="kv-value tabular">{fmtTime(order.updatedAt)}</span></div>
        </div>

        <p className="muted-note" style={{ marginBottom: "0.75rem" }}>
          Ship to: <strong>{order.shippingAddress}</strong>
          {order.notes ? ` · Notes: ${order.notes}` : ""}
        </p>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
            <tr>
              <th>SKU</th>
              <th>Item Name</th>
              <th className="text-right">Qty</th>
              <th className="text-right">Unit Price</th>
              <th className="text-right">Line Total</th>
            </tr>
            </thead>
            <tbody>
            {order.lines.length === 0 ? (
                <tr><td colSpan={5} className="empty-state">No line items returned.</td></tr>
            ) : (
                order.lines.map((line) => (
                    <tr key={line.id}>
                      <td className="mono">{line.sku}</td>
                      <td>{line.itemName}</td>
                      <td className="text-right tabular">{line.quantity}</td>
                      <td className="text-right tabular">{fmtAmount(line.unitPrice)}</td>
                      <td className="text-right tabular"><strong>{fmtAmount(line.lineTotal)}</strong></td>
                    </tr>
                ))
            )}
            </tbody>
          </table>
        </div>

        {showDispatch && canDispatch && (
            <form onSubmit={(e) => void handleDispatch(e)} className="line-editor-wrap">
              <h4 style={{ marginBottom: "0.6rem" }}>Dispatch Shipment</h4>
              <div className="form-grid">
                <div className="field-col">
                  <label htmlFor="disp-num" className="field-label">Shipment Number (max 40)</label>
                  <input id="disp-num" type="text" className="text-input mono" maxLength={40} placeholder="e.g. SHP-2026-001" value={shipmentNumber} onChange={(e) => setShipmentNumber(e.target.value)} disabled={acting} required />
                </div>
                <div className="field-col">
                  <label htmlFor="disp-carrier" className="field-label">Carrier (max 100)</label>
                  <input
                      id="disp-carrier"
                      type="text"
                      list="disp-carrier-options"
                      className="text-input"
                      maxLength={100}
                      placeholder="Select or type carrier..."
                      value={carrier}
                      onChange={(e) => setCarrier(e.target.value)}
                      disabled={acting}
                      required
                  />
                  <datalist id="disp-carrier-options">
                    {SHIPPING_CARRIERS.map((c) => (
                        <option key={c} value={c} />
                    ))}
                  </datalist>
                </div>
                <div className="field-col">
                  <label htmlFor="disp-track" className="field-label">Tracking Number (max 100)</label>
                  <input id="disp-track" type="text" className="text-input mono" maxLength={100} placeholder="e.g. TRK-998877" value={trackingNumber} onChange={(e) => setTrackingNumber(e.target.value)} disabled={acting} required />
                </div>
              </div>
              <div className="form-actions">
                <button type="submit" className="btn btn-primary" disabled={acting}>{acting ? "Dispatching..." : "Confirm Dispatch"}</button>
              </div>
            </form>
        )}

        {linkedShipment && (
            <div className="line-editor-wrap">
              <div className="panel-header" style={{ marginBottom: "0.6rem" }}>
                <h4>
                  Shipment <span className="mono">{linkedShipment.shipmentNumber}</span>{" "}
                  <span className={`pill ${shipmentStatusPill(linkedShipment.status)}`}>{linkedShipment.status}</span>
                </h4>
                {canOperate && linkedShipment.status !== "DELIVERED" && (
                    <div className="inline-actions">
                      {linkedShipment.status === "DISPATCHED" && (
                          <button type="button" className="btn btn-primary btn-sm" disabled={acting} onClick={() => void handleShipmentStatus("IN_TRANSIT")}>
                            Mark In Transit
                          </button>
                      )}
                      <button type="button" className={linkedShipment.status === "IN_TRANSIT" ? "btn btn-primary btn-sm" : "btn btn-secondary btn-sm"} disabled={acting} onClick={() => void handleShipmentStatus("DELIVERED")}>
                        Mark Delivered
                      </button>
                    </div>
                )}
              </div>
              <div className="kv-grid" style={{ marginBottom: 0 }}>
                <div className="kv-item"><span className="kv-label">Carrier</span><span className="kv-value">{linkedShipment.carrier}</span></div>
                <div className="kv-item"><span className="kv-label">Tracking #</span><span className="kv-value mono">{linkedShipment.trackingNumber}</span></div>
                <div className="kv-item"><span className="kv-label">Dispatched</span><span className="kv-value tabular">{fmtTime(linkedShipment.dispatchedAt)}</span></div>
                <div className="kv-item"><span className="kv-label">Delivered</span><span className="kv-value tabular">{fmtTime(linkedShipment.deliveredAt)}</span></div>
              </div>
            </div>
        )}

        <ConfirmModal
            open={confirmCancelOpen}
            title={`Cancel Order ${order.orderNumber}?`}
            description="This action will mark the customer order as CANCELLED and cannot be undone."
            confirmLabel="Cancel Order"
            cancelLabel="Keep Order"
            tone="danger"
            busy={acting}
            onCancel={() => setConfirmCancelOpen(false)}
            onConfirm={() => {
              setConfirmCancelOpen(false);
              void runOrderAction("cancel", "Cancelled");
            }}
        />
      </section>
  );
}