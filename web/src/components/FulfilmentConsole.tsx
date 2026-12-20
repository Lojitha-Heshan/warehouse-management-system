"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common";
import type {
  CustomerOrderResponse,
  OrderStatus,
  ShipmentResponse,
} from "@/types/fulfilment";
import type { CatalogItemResponse, WarehouseResponse } from "@/types/inventory";
import { useAuth } from "./AuthProvider";
import { CreateOrderForm } from "./fulfilment/CreateOrderForm";
import { OrderDetailCard, orderStatusPill } from "./fulfilment/OrderDetailCard";
import { ShipmentsTab } from "./fulfilment/ShipmentsTab";

type ActiveTab = "orders" | "shipments";

const CREATE_CANCEL_ROLES = new Set(["ADMIN", "WAREHOUSE_MANAGER", "ORDER_CLERK"]);
const OPERATE_ROLES = new Set(["ADMIN", "WAREHOUSE_MANAGER", "FULFILMENT_OPERATOR"]);
const PAGE_SIZE = 10;

interface Feedback {
  tone: "ok" | "danger";
  text: string;
  correlationId?: string;
}

function fmtAmount(val: number | string | null | undefined): string {
  if (val === null || val === undefined) return "—";
  const n = Number(val);
  if (Number.isNaN(n)) return String(val);
  return new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(n);
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function FulfilmentConsole() {
  const { user } = useAuth();
  const canCreateCancel = Boolean(user?.roles.some((r) => CREATE_CANCEL_ROLES.has(r)));
  const canOperate = Boolean(user?.roles.some((r) => OPERATE_ROLES.has(r)));

  const [tab, setTab] = useState<ActiveTab>("orders");
  const [feedback, setFeedback] = useState<Feedback | null>(null);

  const [warehouses, setWarehouses] = useState<WarehouseResponse[]>([]);
  const [catalogItems, setCatalogItems] = useState<CatalogItemResponse[]>([]);

  const [statusFilter, setStatusFilter] = useState<"" | OrderStatus>("");
  const [page, setPage] = useState(0);
  const [orderData, setOrderData] = useState<PageResponse<CustomerOrderResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const ordersKey = `${page}|${statusFilter}`;
  const loading = manualLoading || loadedKey !== ordersKey;

  const [formOpen, setFormOpen] = useState(false);
  const [selectedOrder, setSelectedOrder] = useState<CustomerOrderResponse | null>(null);
  const [loadingDetailId, setLoadingDetailId] = useState<string | null>(null);
  const [shipmentsVersion, setShipmentsVersion] = useState(0);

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
      const [whRes, itemRes] = await Promise.allSettled([
        apiFetch<PageResponse<WarehouseResponse>>("/api/warehouses", { params: { page: 0, size: 100 }, signal: ctrl.signal }),
        apiFetch<PageResponse<CatalogItemResponse>>("/api/items", { params: { page: 0, size: 100, activeOnly: true }, signal: ctrl.signal }),
      ]);
      if (ctrl.signal.aborted) return;
      if (whRes.status === "fulfilled") setWarehouses(whRes.value.items);
      if (itemRes.status === "fulfilled") setCatalogItems(itemRes.value.items);
    })();
    return () => ctrl.abort();
  }, []);

  const loadOrders = useCallback(
    async (targetPage: number, st: "" | OrderStatus, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setLoading(true);
      try {
        const res = await apiFetch<PageResponse<CustomerOrderResponse>>("/api/orders", {
          params: { page: targetPage, size: PAGE_SIZE, status: st || undefined },
          correlationId,
          signal,
        });
        setOrderData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load customer orders."), correlationId);
      } finally {
        if (!signal?.aborted) setLoading(false);
      }
    },
    [pushFeedback]
  );

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const res = await apiFetch<PageResponse<CustomerOrderResponse>>("/api/orders", {
          params: { page, size: PAGE_SIZE, status: statusFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setOrderData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load customer orders."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(ordersKey);
      }
    })();
    return () => ctrl.abort();
  }, [page, statusFilter, ordersKey, pushFeedback]);

  async function openOrderDetail(id: string) {
    const correlationId = crypto.randomUUID();
    setLoadingDetailId(id);
    try {
      const full = await apiFetch<CustomerOrderResponse>(`/api/orders/${id}`, { correlationId });
      setFormOpen(false);
      setSelectedOrder(full);
    } catch (err: unknown) {
      pushFeedback("danger", extractError(err, "Failed to load order details."), correlationId);
    } finally {
      setLoadingDetailId(null);
    }
  }

  async function syncOrderAfterShipment(shipment: ShipmentResponse, text: string, correlationId: string) {
    pushFeedback("ok", text, correlationId);
    setShipmentsVersion((v) => v + 1);
    try {
      const refreshed = await apiFetch<CustomerOrderResponse>(`/api/orders/${shipment.orderId}`);
      setSelectedOrder(refreshed);
    } catch {
      // Keep current selection if refetch fails
    }
    await loadOrders(page, statusFilter);
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Order Fulfilment &amp; Shipments</h2>
          <p className="page-subtitle">
            Manage outbound lifecycle (Pending → Reserve → Dispatch → Deliver) via{" "}
            <span className="mono">/api/orders</span> &amp; <span className="mono">/api/shipments</span>
          </p>
        </div>
        <div className="toolbar-group">
          <span className={`pill ${canCreateCancel ? "pill-ok" : "pill-neutral"}`}>{canCreateCancel ? "Create / Cancel" : "No Order Write"}</span>
          <span className={`pill ${canOperate ? "pill-ok" : "pill-neutral"}`}>{canOperate ? "Reserve / Dispatch" : "Read Only"}</span>
        </div>
      </div>

      <div className="tabs" role="tablist" aria-label="Fulfilment sections">
        <button type="button" role="tab" aria-selected={tab === "orders"} className={`tab-btn ${tab === "orders" ? "tab-btn-active" : ""}`} onClick={() => setTab("orders")}>Customer Orders</button>
        <button type="button" role="tab" aria-selected={tab === "shipments"} className={`tab-btn ${tab === "shipments" ? "tab-btn-active" : ""}`} onClick={() => setTab("shipments")}>Shipments</button>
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

      {tab === "orders" && (
        <div className="stack-lg">
          {formOpen && canCreateCancel && (
            <CreateOrderForm
              warehouses={warehouses}
              catalogItems={catalogItems}
              onFeedback={pushFeedback}
              onCancel={() => setFormOpen(false)}
              onSaved={(order, correlationId) => {
                setFormOpen(false);
                setSelectedOrder(order);
                pushFeedback("ok", `Created order ${order.orderNumber}.`, correlationId);
                if (page !== 0) setPage(0);
                else void loadOrders(page, statusFilter);
              }}
            />
          )}

          {selectedOrder && (
            <OrderDetailCard
              key={`${selectedOrder.id}:${selectedOrder.status}`}
              order={selectedOrder}
              warehouseLabel={warehouseMap.get(selectedOrder.warehouseId) || selectedOrder.warehouseId}
              canCreateCancel={canCreateCancel}
              canOperate={canOperate}
              onFeedback={pushFeedback}
              onClose={() => setSelectedOrder(null)}
              onOrderUpdated={(order, text, correlationId) => {
                setSelectedOrder(order);
                pushFeedback("ok", text, correlationId);
                void loadOrders(page, statusFilter);
              }}
              onDispatched={(shipment, correlationId) => {
                void syncOrderAfterShipment(shipment, `Dispatched shipment ${shipment.shipmentNumber} for ${shipment.orderNumber}.`, correlationId);
              }}
              onShipmentUpdated={(shipment, correlationId) => {
                void syncOrderAfterShipment(shipment, `Shipment ${shipment.shipmentNumber} marked ${shipment.status}.`, correlationId);
              }}
            />
          )}

          <section className="card" aria-label="Customer orders list">
            <div className="panel-header">
              <div>
                <h3>Customer Orders</h3>
                <p>Click View to inspect lines, reserve inventory, dispatch shipments, or cancel.</p>
              </div>
              <div className="toolbar-group">
                <select className="select-input" aria-label="Filter orders by status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value as "" | OrderStatus); setPage(0); }}>
                  <option value="">All Statuses</option>
                  <option value="PENDING">PENDING</option>
                  <option value="RESERVED">RESERVED</option>
                  <option value="DISPATCHED">DISPATCHED</option>
                  <option value="DELIVERED">DELIVERED</option>
                  <option value="CANCELLED">CANCELLED</option>
                </select>
                <button type="button" className="btn btn-secondary" disabled={loading} onClick={() => void loadOrders(page, statusFilter)}>Refresh</button>
                {canCreateCancel && (
                  <button type="button" className="btn btn-primary" onClick={() => { setSelectedOrder(null); setFormOpen(true); }}>+ New Order</button>
                )}
              </div>
            </div>

            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Order #</th>
                    <th>Customer</th>
                    <th>Warehouse</th>
                    <th className="text-right">Lines</th>
                    <th className="text-right">Total</th>
                    <th>Status</th>
                    <th className="text-right">Action</th>
                  </tr>
                </thead>
                <tbody>
                  {loading && !orderData ? (
                    <tr><td colSpan={7} className="empty-state">Loading customer orders...</td></tr>
                  ) : !orderData || orderData.items.length === 0 ? (
                    <tr><td colSpan={7} className="empty-state">No customer orders found.</td></tr>
                  ) : (
                    orderData.items.map((ord) => (
                      <tr key={ord.id}>
                        <td className="mono"><strong>{ord.orderNumber}</strong></td>
                        <td>
                          <div>{ord.customerName}</div>
                          {ord.customerEmail && <div className="muted-note">{ord.customerEmail}</div>}
                        </td>
                        <td className="mono">{warehouseMap.get(ord.warehouseId) || ord.warehouseId.slice(0, 8)}</td>
                        <td className="text-right tabular">{ord.lines.length}</td>
                        <td className="text-right tabular"><strong>{fmtAmount(ord.totalAmount)}</strong></td>
                        <td><span className={`pill ${orderStatusPill(ord.status)}`}>{ord.status}</span></td>
                        <td className="text-right">
                          <button type="button" className="btn btn-secondary btn-sm" disabled={loadingDetailId === ord.id} onClick={() => void openOrderDetail(ord.id)}>
                            {loadingDetailId === ord.id ? "..." : "View"}
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {orderData && (
              <div className="pagination-bar">
                <span>
                  Page <strong className="tabular">{orderData.totalPages === 0 ? 0 : orderData.page + 1}</strong> of{" "}
                  <strong className="tabular">{orderData.totalPages}</strong> ·{" "}
                  <strong className="tabular">{orderData.totalElements}</strong> total order{orderData.totalElements === 1 ? "" : "s"}
                </span>
                <div className="pagination-controls">
                  <button type="button" className="btn btn-secondary btn-sm" disabled={orderData.first || loading} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</button>
                  <button type="button" className="btn btn-secondary btn-sm" disabled={orderData.last || loading} onClick={() => setPage((p) => p + 1)}>Next</button>
                </div>
              </div>
            )}
          </section>
        </div>
      )}

      {tab === "shipments" && (
        <ShipmentsTab
          canOperate={canOperate}
          refreshToken={shipmentsVersion}
          onFeedback={pushFeedback}
          onChanged={() => { void loadOrders(page, statusFilter); }}
        />
      )}
    </div>
  );
}
