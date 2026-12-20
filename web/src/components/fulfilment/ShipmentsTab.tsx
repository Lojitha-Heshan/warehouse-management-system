"use client";

import { useCallback, useEffect, useState } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common";
import type {
  ShipmentResponse,
  ShipmentStatus,
  UpdateShipmentStatusRequest,
} from "@/types/fulfilment";
import { shipmentStatusPill } from "./OrderDetailCard";

interface ShipmentsTabProps {
  canOperate: boolean;
  refreshToken: number;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
  onChanged: () => void;
}

const PAGE_SIZE = 10;

function fmtTime(iso: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(d);
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function ShipmentsTab({ canOperate, refreshToken, onFeedback, onChanged }: ShipmentsTabProps) {
  const [statusFilter, setStatusFilter] = useState<"" | ShipmentStatus>("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<ShipmentResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const shipmentsKey = `${page}|${statusFilter}|${refreshToken}`;
  const loading = manualLoading || loadedKey !== shipmentsKey;
  const [busyId, setBusyId] = useState<string | null>(null);

  const loadShipments = useCallback(
    async (targetPage: number, targetStatus: "" | ShipmentStatus, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setLoading(true);
      try {
        const res = await apiFetch<PageResponse<ShipmentResponse>>("/api/shipments", {
          params: { page: targetPage, size: PAGE_SIZE, status: targetStatus || undefined },
          correlationId,
          signal,
        });
        setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load shipments."), correlationId);
      } finally {
        if (!signal?.aborted) setLoading(false);
      }
    },
    [onFeedback]
  );

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const res = await apiFetch<PageResponse<ShipmentResponse>>("/api/shipments", {
          params: { page, size: PAGE_SIZE, status: statusFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load shipments."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(shipmentsKey);
      }
    })();
    return () => ctrl.abort();
  }, [page, statusFilter, shipmentsKey, onFeedback]);

  async function updateStatus(shipment: ShipmentResponse, nextStatus: ShipmentStatus) {
    const correlationId = crypto.randomUUID();
    setBusyId(shipment.id);
    try {
      const body: UpdateShipmentStatusRequest = { status: nextStatus };
      const updated = await apiFetch<ShipmentResponse>(`/api/shipments/${shipment.id}/status`, {
        method: "PATCH",
        body,
        correlationId,
      });
      onFeedback("ok", `Shipment ${updated.shipmentNumber} marked ${updated.status}.`, correlationId);
      onChanged();
      await loadShipments(page, statusFilter);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to update shipment status."), correlationId);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <section className="card" aria-label="Shipments list">
      <div className="panel-header">
        <div>
          <h3>Shipments</h3>
          <p>Dispatched outbound parcels tracked from carrier handoff to delivery.</p>
        </div>
        <div className="toolbar-group">
          <select className="select-input" aria-label="Filter shipments by status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value as "" | ShipmentStatus); setPage(0); }}>
            <option value="">All Statuses</option>
            <option value="DISPATCHED">DISPATCHED</option>
            <option value="IN_TRANSIT">IN_TRANSIT</option>
            <option value="DELIVERED">DELIVERED</option>
          </select>
          <button type="button" className="btn btn-secondary" disabled={loading} onClick={() => void loadShipments(page, statusFilter)}>Refresh</button>
        </div>
      </div>

      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Shipment #</th>
              <th>Order #</th>
              <th>Customer</th>
              <th>Carrier / Tracking</th>
              <th>Dispatched</th>
              <th>Status</th>
              <th className="text-right">Action</th>
            </tr>
          </thead>
          <tbody>
            {loading && !data ? (
              <tr><td colSpan={7} className="empty-state">Loading shipments...</td></tr>
            ) : !data || data.items.length === 0 ? (
              <tr><td colSpan={7} className="empty-state">No shipments found.</td></tr>
            ) : (
              data.items.map((s) => (
                <tr key={s.id}>
                  <td className="mono"><strong>{s.shipmentNumber}</strong></td>
                  <td className="mono">{s.orderNumber}</td>
                  <td>
                    <div>{s.customerName}</div>
                    <div className="muted-note">{s.shippingAddress}</div>
                  </td>
                  <td>
                    <div>{s.carrier}</div>
                    <div className="muted-note mono">{s.trackingNumber}</div>
                  </td>
                  <td className="tabular">
                    <div>{fmtTime(s.dispatchedAt)}</div>
                    {s.deliveredAt && <div className="muted-note">Del: {fmtTime(s.deliveredAt)}</div>}
                  </td>
                  <td><span className={`pill ${shipmentStatusPill(s.status)}`}>{s.status}</span></td>
                  <td className="text-right">
                    {canOperate && s.status !== "DELIVERED" ? (
                      <div className="inline-actions">
                        {s.status === "DISPATCHED" && (
                          <button type="button" className="btn btn-primary btn-sm" disabled={busyId === s.id} onClick={() => void updateStatus(s, "IN_TRANSIT")}>
                            In Transit
                          </button>
                        )}
                        <button type="button" className={s.status === "IN_TRANSIT" ? "btn btn-primary btn-sm" : "btn btn-secondary btn-sm"} disabled={busyId === s.id} onClick={() => void updateStatus(s, "DELIVERED")}>
                          Deliver
                        </button>
                      </div>
                    ) : (
                      <span className="muted-note">—</span>
                    )}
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
            <strong className="tabular">{data.totalElements}</strong> total shipment{data.totalElements === 1 ? "" : "s"}
          </span>
          <div className="pagination-controls">
            <button type="button" className="btn btn-secondary btn-sm" disabled={data.first || loading} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={data.last || loading} onClick={() => setPage((p) => p + 1)}>Next</button>
          </div>
        </div>
      )}
    </section>
  );
}
