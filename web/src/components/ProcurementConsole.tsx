"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common";
import type { CatalogItemResponse, WarehouseResponse } from "@/types/inventory";
import {
  normalizeSpringPage,
  type NormalizedPage,
  type PurchaseOrderResponse,
  type PurchaseOrderStatus,
  type SupplierResponse,
} from "@/types/procurement";
import { useAuth } from "./AuthProvider";
import { poStatusPill, PurchaseOrderDetailCard } from "./procurement/PurchaseOrderDetailCard";
import { PurchaseOrderForm } from "./procurement/PurchaseOrderForm";
import { SuppliersTab } from "./procurement/SuppliersTab";

type ActiveTab = "orders" | "suppliers";

const VIEW_ROLES = new Set(["ADMIN", "PROCUREMENT_MANAGER", "PROCUREMENT_OFFICER", "WAREHOUSE_STAFF"]);
const WRITE_ROLES = new Set(["ADMIN", "PROCUREMENT_MANAGER", "PROCUREMENT_OFFICER"]);
const APPROVE_ROLES = new Set(["ADMIN", "PROCUREMENT_MANAGER"]);
const RECEIVE_ROLES = new Set(["ADMIN", "WAREHOUSE_MANAGER", "WAREHOUSE_OPERATOR"]);
const PAGE_SIZE = 10;

interface Feedback {
  tone: "ok" | "danger";
  text: string;
  correlationId?: string;
}

function money(val: number | string, currency: string): string {
  const n = Number(val);
  if (Number.isNaN(n)) return `${currency} ${val}`;
  return `${currency} ${new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(n)}`;
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) {
    if (err.status === 403) {
      return `HTTP 403: Access denied. Reading procurement requires ADMIN, PROCUREMENT_MANAGER, PROCUREMENT_OFFICER, or WAREHOUSE_STAFF.`;
    }
    return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  }
  return err instanceof Error ? err.message : fallback;
}

export function ProcurementConsole() {
  const { user } = useAuth();
  const canView = Boolean(user?.roles.some((r) => VIEW_ROLES.has(r)));
  const canWrite = Boolean(user?.roles.some((r) => WRITE_ROLES.has(r)));
  const canApprove = Boolean(user?.roles.some((r) => APPROVE_ROLES.has(r)));
  const canReceive = Boolean(user?.roles.some((r) => RECEIVE_ROLES.has(r)));

  const [tab, setTab] = useState<ActiveTab>("orders");
  const [feedback, setFeedback] = useState<Feedback | null>(null);
  const [lookupsVersion, setLookupsVersion] = useState(0);

  const [suppliers, setSuppliers] = useState<SupplierResponse[]>([]);
  const [warehouses, setWarehouses] = useState<WarehouseResponse[]>([]);
  const [catalogItems, setCatalogItems] = useState<CatalogItemResponse[]>([]);

  const [statusFilter, setStatusFilter] = useState<"" | PurchaseOrderStatus>("");
  const [supplierFilter, setSupplierFilter] = useState("");
  const [page, setPage] = useState(0);
  const [poData, setPoData] = useState<NormalizedPage<PurchaseOrderResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const ordersKey = `${page}|${statusFilter}|${supplierFilter}`;
  const loading = canView && (manualLoading || loadedKey !== ordersKey);

  const [selectedPo, setSelectedPo] = useState<PurchaseOrderResponse | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [editingPo, setEditingPo] = useState<PurchaseOrderResponse | null>(null);
  const [loadingDetailId, setLoadingDetailId] = useState<string | null>(null);

  const pushFeedback = useCallback((tone: "ok" | "danger", text: string, correlationId?: string) => {
    setFeedback({ tone, text, correlationId });
  }, []);

  const warehouseMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const w of warehouses) map.set(w.id, `${w.code} — ${w.name}`);
    return map;
  }, [warehouses]);

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const [supRes, whRes, itemRes] = await Promise.allSettled([
        canView ? apiFetch<unknown>("/api/suppliers", { params: { page: 0, size: 100 }, signal: ctrl.signal }) : Promise.resolve(null),
        apiFetch<PageResponse<WarehouseResponse>>("/api/warehouses", { params: { page: 0, size: 100 }, signal: ctrl.signal }),
        apiFetch<PageResponse<CatalogItemResponse>>("/api/items", { params: { page: 0, size: 100, activeOnly: true }, signal: ctrl.signal }),
      ]);
      if (ctrl.signal.aborted) return;
      if (supRes.status === "fulfilled" && supRes.value) {
        setSuppliers(normalizeSpringPage<SupplierResponse>(supRes.value).content);
      }
      if (whRes.status === "fulfilled") setWarehouses(whRes.value.items);
      if (itemRes.status === "fulfilled") setCatalogItems(itemRes.value.items);
    })();
    return () => ctrl.abort();
  }, [canView, lookupsVersion]);

  const loadOrders = useCallback(
    async (targetPage: number, st: "" | PurchaseOrderStatus, supId: string, signal?: AbortSignal) => {
      if (!canView) {
        setLoading(false);
        return;
      }
      const correlationId = crypto.randomUUID();
      setLoading(true);
      try {
        const raw = await apiFetch<unknown>("/api/purchase-orders", {
          params: { page: targetPage, size: PAGE_SIZE, status: st || undefined, supplierId: supId || undefined },
          correlationId,
          signal,
        });
        setPoData(normalizeSpringPage<PurchaseOrderResponse>(raw));
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load purchase orders."), correlationId);
      } finally {
        if (!signal?.aborted) setLoading(false);
      }
    },
    [canView, pushFeedback]
  );

  useEffect(() => {
    if (!canView) return;
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const raw = await apiFetch<unknown>("/api/purchase-orders", {
          params: { page, size: PAGE_SIZE, status: statusFilter || undefined, supplierId: supplierFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setPoData(normalizeSpringPage<PurchaseOrderResponse>(raw));
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load purchase orders."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(ordersKey);
      }
    })();
    return () => ctrl.abort();
  }, [canView, page, statusFilter, supplierFilter, ordersKey, pushFeedback]);

  async function openPoDetail(id: string, openForEdit = false) {
    const correlationId = crypto.randomUUID();
    setLoadingDetailId(id);
    try {
      const full = await apiFetch<PurchaseOrderResponse>(`/api/purchase-orders/${id}`, { correlationId });
      if (openForEdit) {
        setSelectedPo(null);
        setEditingPo(full);
        setFormOpen(true);
      } else {
        setFormOpen(false);
        setEditingPo(null);
        setSelectedPo(full);
      }
    } catch (err: unknown) {
      pushFeedback("danger", extractError(err, "Failed to load purchase order details."), correlationId);
    } finally {
      setLoadingDetailId(null);
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Procurement &amp; Suppliers</h2>
          <p className="page-subtitle">
            Manage vendors and PO lifecycle (Draft → Submit → Approve → Receive) via{" "}
            <span className="mono">/api/suppliers</span> &amp; <span className="mono">/api/purchase-orders</span>
          </p>
        </div>
        <div className="toolbar-group">
          <span className={`pill ${canWrite ? "pill-ok" : "pill-neutral"}`}>{canWrite ? "PO Write" : "PO Read"}</span>
          <span className={`pill ${canApprove ? "pill-ok" : "pill-neutral"}`}>{canApprove ? "Approve / Cancel" : "No Approval"}</span>
          <span className={`pill ${canReceive ? "pill-ok" : "pill-neutral"}`}>{canReceive ? "GRN Receive" : "No Receive"}</span>
        </div>
      </div>

      <div className="tabs" role="tablist" aria-label="Procurement sections">
        <button type="button" role="tab" aria-selected={tab === "orders"} className={`tab-btn ${tab === "orders" ? "tab-btn-active" : ""}`} onClick={() => setTab("orders")}>Purchase Orders</button>
        <button type="button" role="tab" aria-selected={tab === "suppliers"} className={`tab-btn ${tab === "suppliers" ? "tab-btn-active" : ""}`} onClick={() => setTab("suppliers")}>Suppliers</button>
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

      {!canView && (
        <div className="banner banner-danger" role="alert">
          <div>
            <strong>Restricted:</strong> Your Keycloak roles ({user?.roles.join(", ") || "none"}) do not include{" "}
            <span className="mono">ADMIN</span>, <span className="mono">PROCUREMENT_MANAGER</span>,{" "}
            <span className="mono">PROCUREMENT_OFFICER</span>, or <span className="mono">WAREHOUSE_STAFF</span> required to view procurement records.
          </div>
        </div>
      )}

      {canView && tab === "orders" && (
        <div className="stack-lg">
          {formOpen && canWrite && (
            <PurchaseOrderForm
              key={editingPo ? `${editingPo.id}:${editingPo.version}` : "new"}
              editing={editingPo}
              suppliers={suppliers}
              warehouses={warehouses}
              catalogItems={catalogItems}
              onFeedback={pushFeedback}
              onCancel={() => { setFormOpen(false); setEditingPo(null); }}
              onSaved={(po, correlationId, isEdit) => {
                setFormOpen(false);
                setEditingPo(null);
                setSelectedPo(po);
                pushFeedback("ok", `${isEdit ? "Updated" : "Created"} draft PO ${po.poNumber}.`, correlationId);
                if (!isEdit && page !== 0) setPage(0);
                else void loadOrders(page, statusFilter, supplierFilter);
              }}
            />
          )}

          {selectedPo && (
            <PurchaseOrderDetailCard
              key={`${selectedPo.id}:${selectedPo.version}`}
              po={selectedPo}
              warehouseLabel={warehouseMap.get(selectedPo.warehouseId) || selectedPo.warehouseId}
              canWrite={canWrite}
              canApprove={canApprove}
              canReceive={canReceive}
              onFeedback={pushFeedback}
              onClose={() => setSelectedPo(null)}
              onEdit={(po) => { setSelectedPo(null); setEditingPo(po); setFormOpen(true); }}
              onUpdated={(po, text, correlationId) => {
                setSelectedPo(po);
                pushFeedback("ok", text, correlationId);
                void loadOrders(page, statusFilter, supplierFilter);
              }}
            />
          )}

          <section className="card" aria-label="Purchase orders list">
            <div className="panel-header">
              <div>
                <h3>Purchase Orders</h3>
                <p>Sorted newest first. Click View to inspect line items or run workflow transitions.</p>
              </div>
              <div className="toolbar-group">
                <select className="select-input" aria-label="Filter POs by status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value as "" | PurchaseOrderStatus); setPage(0); }}>
                  <option value="">All Statuses</option>
                  <option value="DRAFT">DRAFT</option>
                  <option value="SUBMITTED">SUBMITTED</option>
                  <option value="APPROVED">APPROVED</option>
                  <option value="PARTIALLY_RECEIVED">PARTIALLY_RECEIVED</option>
                  <option value="RECEIVED">RECEIVED</option>
                  <option value="CANCELLED">CANCELLED</option>
                </select>
                <select className="select-input" aria-label="Filter POs by supplier" value={supplierFilter} onChange={(e) => { setSupplierFilter(e.target.value); setPage(0); }}>
                  <option value="">All Suppliers</option>
                  {suppliers.map((s) => <option key={s.id} value={s.id}>{s.code} — {s.name}</option>)}
                </select>
                <button type="button" className="btn btn-secondary" disabled={loading} onClick={() => void loadOrders(page, statusFilter, supplierFilter)}>Refresh</button>
                {canWrite && (
                  <button type="button" className="btn btn-primary" onClick={() => { setSelectedPo(null); setEditingPo(null); setFormOpen(true); }}>+ New PO</button>
                )}
              </div>
            </div>

            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>PO #</th>
                    <th>Supplier</th>
                    <th>Warehouse</th>
                    <th>Expected</th>
                    <th className="text-right">Total</th>
                    <th>Status</th>
                    <th className="text-right">Action</th>
                  </tr>
                </thead>
                <tbody>
                  {loading && !poData ? (
                    <tr><td colSpan={7} className="empty-state">Loading purchase orders...</td></tr>
                  ) : !poData || poData.content.length === 0 ? (
                    <tr><td colSpan={7} className="empty-state">No purchase orders found.</td></tr>
                  ) : (
                    poData.content.map((po) => (
                      <tr key={po.id}>
                        <td className="mono"><strong>{po.poNumber}</strong></td>
                        <td>
                          <div>{po.supplierName}</div>
                          <div className="muted-note mono">{po.supplierCode}</div>
                        </td>
                        <td className="mono">{warehouseMap.get(po.warehouseId) || po.warehouseId.slice(0, 8)}</td>
                        <td className="tabular">{po.expectedDeliveryDate || "—"}</td>
                        <td className="text-right tabular"><strong>{money(po.totalAmount, po.currency)}</strong></td>
                        <td><span className={`pill ${poStatusPill(po.status)}`}>{po.status}</span></td>
                        <td className="text-right">
                          <div className="inline-actions">
                            <button type="button" className="btn btn-secondary btn-sm" disabled={loadingDetailId === po.id} onClick={() => void openPoDetail(po.id, false)}>
                              {loadingDetailId === po.id ? "..." : "View"}
                            </button>
                            {canWrite && po.status === "DRAFT" && (
                              <button type="button" className="btn btn-secondary btn-sm" disabled={loadingDetailId === po.id} onClick={() => void openPoDetail(po.id, true)}>Edit</button>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {poData && (
              <div className="pagination-bar">
                <span>
                  Page <strong className="tabular">{poData.totalPages === 0 ? 0 : poData.page + 1}</strong> of{" "}
                  <strong className="tabular">{poData.totalPages}</strong> ·{" "}
                  <strong className="tabular">{poData.totalElements}</strong> total PO{poData.totalElements === 1 ? "" : "s"}
                </span>
                <div className="pagination-controls">
                  <button type="button" className="btn btn-secondary btn-sm" disabled={poData.first || loading} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</button>
                  <button type="button" className="btn btn-secondary btn-sm" disabled={poData.last || loading} onClick={() => setPage((p) => p + 1)}>Next</button>
                </div>
              </div>
            )}
          </section>
        </div>
      )}

      {canView && tab === "suppliers" && (
        <SuppliersTab canWrite={canWrite} canChangeStatus={canApprove} onFeedback={pushFeedback} onChanged={() => setLookupsVersion((v) => v + 1)} />
      )}
    </div>
  );
}
