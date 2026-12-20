"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common";
import type {
  CatalogItemResponse,
  MovementType,
  RecordStockMovementRequest,
  StockBalanceResponse,
  StockMovementResponse,
  WarehouseResponse,
} from "@/types/inventory";
import { useAuth } from "./AuthProvider";
import { CatalogItemsTab } from "./inventory/CatalogItemsTab";
import { WarehousesTab } from "./inventory/WarehousesTab";

type ActiveTab = "balances" | "movements" | "warehouses" | "items";

const MASTER_DATA_ROLES = new Set(["ADMIN", "WAREHOUSE_MANAGER"]);
const MOVEMENT_ROLES = new Set([
  "ADMIN",
  "WAREHOUSE_MANAGER",
  "WAREHOUSE_OPERATOR",
  "INVENTORY_CLERK",
]);
const PAGE_SIZE = 10;

const MOVEMENT_TYPES: MovementType[] = [
  "INBOUND_RECEIPT",
  "OUTBOUND_DISPATCH",
  "RESERVE",
  "RELEASE_RESERVATION",
  "ADJUSTMENT_IN",
  "ADJUSTMENT_OUT",
];

interface Feedback {
  tone: "ok" | "danger";
  text: string;
  correlationId?: string;
}

function formatInt(value: number): string {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value);
}

function formatTime(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(d);
}

function movementPill(type: MovementType): string {
  if (type === "INBOUND_RECEIPT" || type === "ADJUSTMENT_IN") return "pill-ok";
  if (type === "RELEASE_RESERVATION") return "pill-info";
  if (type === "RESERVE" || type === "ADJUSTMENT_OUT") return "pill-warn";
  return "pill-danger";
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) {
    return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  }
  return err instanceof Error ? err.message : fallback;
}

export function InventoryConsole() {
  const { user } = useAuth();
  const canManageMasterData = Boolean(user?.roles.some((r) => MASTER_DATA_ROLES.has(r)));
  const canRecordMovement = Boolean(user?.roles.some((r) => MOVEMENT_ROLES.has(r)));

  const [tab, setTab] = useState<ActiveTab>("balances");
  const [feedback, setFeedback] = useState<Feedback | null>(null);

  const [warehouseOptions, setWarehouseOptions] = useState<WarehouseResponse[]>([]);
  const [itemOptions, setItemOptions] = useState<CatalogItemResponse[]>([]);
  const [lookupsVersion, setLookupsVersion] = useState(0);
  const [dataVersion, setDataVersion] = useState(0);

  // Stock Balances state
  const [balanceWhFilter, setBalanceWhFilter] = useState("");
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [balancesPage, setBalancesPage] = useState(0);
  const [balancesData, setBalancesData] = useState<PageResponse<StockBalanceResponse> | null>(null);
  const [lowStockItems, setLowStockItems] = useState<StockBalanceResponse[]>([]);
  const [balancesManualLoading, setBalancesLoading] = useState(false);
  const [balancesLoadedKey, setBalancesLoadedKey] = useState("");
  const balancesKey = `${balancesPage}|${balanceWhFilter}|${lowStockOnly}|${dataVersion}`;
  const balancesLoading = balancesManualLoading || balancesLoadedKey !== balancesKey;

  // Stock Movements state
  const [movementWhFilter, setMovementWhFilter] = useState("");
  const [movementsPage, setMovementsPage] = useState(0);
  const [movementsData, setMovementsData] = useState<PageResponse<StockMovementResponse> | null>(null);
  const [movementsManualLoading, setMovementsLoading] = useState(false);
  const [movementsLoadedKey, setMovementsLoadedKey] = useState("");
  const movementsKey = `${movementsPage}|${movementWhFilter}|${dataVersion}`;
  const movementsLoading = movementsManualLoading || movementsLoadedKey !== movementsKey;

  // Record Movement form state
  const [refNumber, setRefNumber] = useState("");
  const [mvWarehouseId, setMvWarehouseId] = useState("");
  const [mvItemId, setMvItemId] = useState("");
  const [mvType, setMvType] = useState<MovementType>("INBOUND_RECEIPT");
  const [mvQty, setMvQty] = useState("1");
  const [mvFromReserved, setMvFromReserved] = useState(false);
  const [mvReason, setMvReason] = useState("");
  const [recording, setRecording] = useState(false);

  const pushFeedback = useCallback((tone: "ok" | "danger", text: string, correlationId?: string) => {
    setFeedback({ tone, text, correlationId });
  }, []);

  const bumpLookups = useCallback(() => {
    setLookupsVersion((v) => v + 1);
    setDataVersion((v) => v + 1);
  }, []);

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      try {
        const [whRes, itemRes] = await Promise.all([
          apiFetch<PageResponse<WarehouseResponse>>("/api/warehouses", {
            params: { page: 0, size: 100 },
            signal: ctrl.signal,
          }),
          apiFetch<PageResponse<CatalogItemResponse>>("/api/items", {
            params: { page: 0, size: 100, activeOnly: false },
            signal: ctrl.signal,
          }),
        ]);
        setWarehouseOptions(whRes.items);
        setItemOptions(itemRes.items);
        setMvWarehouseId((prev) => prev || whRes.items[0]?.id || "");
        setMvItemId((prev) => prev || itemRes.items.find((i) => i.active)?.id || itemRes.items[0]?.id || "");
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
      }
    })();
    return () => ctrl.abort();
  }, [lookupsVersion]);

  const loadBalances = useCallback(
    async (page: number, whId: string, onlyLow: boolean, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setBalancesLoading(true);
      try {
        if (onlyLow) {
          const list = await apiFetch<StockBalanceResponse[]>("/api/inventory/low-stock", {
            correlationId,
            signal,
          });
          setLowStockItems(list);
        } else {
          const res = await apiFetch<PageResponse<StockBalanceResponse>>("/api/inventory", {
            params: { page, size: PAGE_SIZE, warehouseId: whId || undefined },
            correlationId,
            signal,
          });
          setBalancesData(res);
        }
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load stock balances."), correlationId);
      } finally {
        if (!signal?.aborted) setBalancesLoading(false);
      }
    },
    [pushFeedback]
  );

  const loadMovements = useCallback(
    async (page: number, whId: string, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setMovementsLoading(true);
      try {
        const res = await apiFetch<PageResponse<StockMovementResponse>>("/api/stock-movements", {
          params: { page, size: PAGE_SIZE, warehouseId: whId || undefined },
          correlationId,
          signal,
        });
        setMovementsData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load stock movements."), correlationId);
      } finally {
        if (!signal?.aborted) setMovementsLoading(false);
      }
    },
    [pushFeedback]
  );

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        if (lowStockOnly) {
          const list = await apiFetch<StockBalanceResponse[]>("/api/inventory/low-stock", {
            correlationId,
            signal: ctrl.signal,
          });
          if (!ctrl.signal.aborted) setLowStockItems(list);
        } else {
          const res = await apiFetch<PageResponse<StockBalanceResponse>>("/api/inventory", {
            params: { page: balancesPage, size: PAGE_SIZE, warehouseId: balanceWhFilter || undefined },
            correlationId,
            signal: ctrl.signal,
          });
          if (!ctrl.signal.aborted) setBalancesData(res);
        }
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load stock balances."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setBalancesLoadedKey(balancesKey);
      }
    })();
    return () => ctrl.abort();
  }, [balancesPage, balanceWhFilter, lowStockOnly, balancesKey, pushFeedback]);

  useEffect(() => {
    const ctrl = new AbortController();
    void (async () => {
      const correlationId = crypto.randomUUID();
      try {
        const res = await apiFetch<PageResponse<StockMovementResponse>>("/api/stock-movements", {
          params: { page: movementsPage, size: PAGE_SIZE, warehouseId: movementWhFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setMovementsData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        pushFeedback("danger", extractError(err, "Failed to load stock movements."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setMovementsLoadedKey(movementsKey);
      }
    })();
    return () => ctrl.abort();
  }, [movementsPage, movementWhFilter, movementsKey, pushFeedback]);

  const visibleBalances = useMemo(() => {
    if (!lowStockOnly) return balancesData?.items ?? [];
    return balanceWhFilter
      ? lowStockItems.filter((b) => b.warehouseId === balanceWhFilter)
      : lowStockItems;
  }, [lowStockOnly, balancesData, lowStockItems, balanceWhFilter]);

  async function handleRecordMovement(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const ref = refNumber.trim();
    const qty = Number(mvQty);
    if (!ref || !mvWarehouseId || !mvItemId) {
      pushFeedback("danger", "Reference number, warehouse, and item are required.");
      return;
    }
    if (!Number.isInteger(qty) || qty < 1) {
      pushFeedback("danger", "Quantity must be a whole number of at least 1.");
      return;
    }

    const body: RecordStockMovementRequest = {
      referenceNumber: ref,
      warehouseId: mvWarehouseId,
      itemId: mvItemId,
      movementType: mvType,
      quantity: qty,
      fromReserved: mvType === "OUTBOUND_DISPATCH" ? mvFromReserved : undefined,
      reason: mvReason.trim() || undefined,
    };

    const correlationId = crypto.randomUUID();
    setRecording(true);
    setFeedback(null);
    try {
      const created = await apiFetch<StockMovementResponse>("/api/stock-movements", {
        method: "POST",
        body,
        correlationId,
      });
      setRefNumber("");
      setMvQty("1");
      setMvFromReserved(false);
      setMvReason("");
      pushFeedback(
        "ok",
        `Recorded ${created.movementType} (${formatInt(created.quantity)}) for ${created.sku} at ${created.warehouseCode}. Balance after: ${formatInt(created.balanceAfter)}.`,
        correlationId
      );
      setMovementsPage(0);
      setDataVersion((v) => v + 1);
    } catch (err: unknown) {
      pushFeedback("danger", extractError(err, "Failed to record stock movement."), correlationId);
    } finally {
      setRecording(false);
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Warehouses &amp; Inventory</h2>
          <p className="page-subtitle">
            Manage facilities, SKU catalog, stock balances, and ledger movements via{" "}
            <span className="mono">/api/warehouses</span>, <span className="mono">/api/items</span>,{" "}
            <span className="mono">/api/inventory</span> &amp; <span className="mono">/api/stock-movements</span>
          </p>
        </div>
        <div className="toolbar-group">
          <span className={`pill ${canManageMasterData ? "pill-ok" : "pill-neutral"}`}>
            {canManageMasterData ? "Master Data: Write" : "Master Data: Read-only"}
          </span>
          <span className={`pill ${canRecordMovement ? "pill-ok" : "pill-neutral"}`}>
            {canRecordMovement ? "Movements: Write" : "Movements: Read-only"}
          </span>
        </div>
      </div>

      <div className="tabs" role="tablist" aria-label="Inventory sections">
        <button type="button" role="tab" aria-selected={tab === "balances"} className={`tab-btn ${tab === "balances" ? "tab-btn-active" : ""}`} onClick={() => setTab("balances")}>
          Stock Balances
        </button>
        <button type="button" role="tab" aria-selected={tab === "movements"} className={`tab-btn ${tab === "movements" ? "tab-btn-active" : ""}`} onClick={() => setTab("movements")}>
          Stock Movements
        </button>
        <button type="button" role="tab" aria-selected={tab === "warehouses"} className={`tab-btn ${tab === "warehouses" ? "tab-btn-active" : ""}`} onClick={() => setTab("warehouses")}>
          Warehouses
        </button>
        <button type="button" role="tab" aria-selected={tab === "items"} className={`tab-btn ${tab === "items" ? "tab-btn-active" : ""}`} onClick={() => setTab("items")}>
          Catalog Items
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

      {tab === "balances" && (
        <section className="card" aria-label="Stock balances">
          <div className="panel-header">
            <div>
              <h3>Stock Balances</h3>
              <p>{lowStockOnly ? "Showing items at or below reorder level (/api/inventory/low-stock)." : "Current on-hand, reserved, and available quantities by warehouse and SKU."}</p>
            </div>
            <div className="toolbar-group">
              <select className="select-input" aria-label="Filter balances by warehouse" value={balanceWhFilter} onChange={(e) => { setBalanceWhFilter(e.target.value); setBalancesPage(0); }}>
                <option value="">All Warehouses</option>
                {warehouseOptions.map((wh) => (
                  <option key={wh.id} value={wh.id}>{wh.code} — {wh.name}</option>
                ))}
              </select>
              <label className="checkbox-row">
                <input type="checkbox" checked={lowStockOnly} onChange={(e) => { setLowStockOnly(e.target.checked); setBalancesPage(0); }} />
                <span>Low stock only</span>
              </label>
              <button type="button" className="btn btn-secondary" disabled={balancesLoading} onClick={() => void loadBalances(balancesPage, balanceWhFilter, lowStockOnly)}>
                Refresh
              </button>
            </div>
          </div>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Warehouse</th>
                  <th>SKU / Item</th>
                  <th className="text-right">On Hand</th>
                  <th className="text-right">Reserved</th>
                  <th className="text-right">Available</th>
                  <th className="text-right">Reorder</th>
                  <th>Status</th>
                  <th>Updated</th>
                </tr>
              </thead>
              <tbody>
                {balancesLoading && visibleBalances.length === 0 ? (
                  <tr><td colSpan={8} className="empty-state">Loading stock balances...</td></tr>
                ) : visibleBalances.length === 0 ? (
                  <tr><td colSpan={8} className="empty-state">{lowStockOnly ? "No low-stock balances found." : "No stock balances recorded yet."}</td></tr>
                ) : (
                  visibleBalances.map((b) => {
                    const outOfStock = b.availableQty <= 0;
                    const badgeClass = outOfStock ? "pill-danger" : b.lowStock ? "pill-warn" : "pill-ok";
                    const badgeText = outOfStock ? "OUT OF STOCK" : b.lowStock ? "LOW STOCK" : "HEALTHY";
                    return (
                      <tr key={b.id}>
                        <td>
                          <div className="mono">{b.warehouseCode}</div>
                          <div className="muted-note">{b.warehouseName}</div>
                        </td>
                        <td>
                          <div className="mono">{b.sku}</div>
                          <div>{b.itemName}</div>
                        </td>
                        <td className="text-right tabular">{formatInt(b.onHandQty)}</td>
                        <td className="text-right tabular">{formatInt(b.reservedQty)}</td>
                        <td className="text-right tabular"><strong>{formatInt(b.availableQty)}</strong></td>
                        <td className="text-right tabular">{formatInt(b.reorderLevel)}</td>
                        <td><span className={`pill ${badgeClass}`}>{badgeText}</span></td>
                        <td className="tabular">{formatTime(b.updatedAt)}</td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>

          {!lowStockOnly && balancesData && (
            <div className="pagination-bar">
              <span>
                Page <strong className="tabular">{balancesData.totalPages === 0 ? 0 : balancesData.page + 1}</strong> of{" "}
                <strong className="tabular">{balancesData.totalPages}</strong> ·{" "}
                <strong className="tabular">{formatInt(balancesData.totalElements)}</strong> total balance
                {balancesData.totalElements === 1 ? "" : "s"}
              </span>
              <div className="pagination-controls">
                <button type="button" className="btn btn-secondary btn-sm" disabled={balancesData.first || balancesLoading} onClick={() => setBalancesPage((p) => Math.max(0, p - 1))}>Previous</button>
                <button type="button" className="btn btn-secondary btn-sm" disabled={balancesData.last || balancesLoading} onClick={() => setBalancesPage((p) => p + 1)}>Next</button>
              </div>
            </div>
          )}
        </section>
      )}

      {tab === "movements" && (
        <div className="stack-lg">
          {canRecordMovement && (
            <section className="card" aria-label="Record stock movement">
              <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
                <div>
                  <h3>Record Stock Movement</h3>
                  <p>Post an immutable ledger entry to update on-hand or reserved stock quantities.</p>
                </div>
              </div>
              {warehouseOptions.length === 0 || itemOptions.length === 0 ? (
                <p className="muted-note">Create at least one warehouse and one catalog item before recording a stock movement.</p>
              ) : (
                <form onSubmit={(e) => void handleRecordMovement(e)}>
                  <div className="form-grid">
                    <div className="field-col">
                      <label htmlFor="mv-ref" className="field-label">Reference Number (max 64)</label>
                      <input id="mv-ref" type="text" className="text-input mono" maxLength={64} placeholder="e.g. RCV-2026-001" value={refNumber} onChange={(e) => setRefNumber(e.target.value)} disabled={recording} required />
                    </div>
                    <div className="field-col">
                      <label htmlFor="mv-wh" className="field-label">Warehouse</label>
                      <select id="mv-wh" className="select-input" value={mvWarehouseId} onChange={(e) => setMvWarehouseId(e.target.value)} disabled={recording} required>
                        {warehouseOptions.map((wh) => (
                          <option key={wh.id} value={wh.id}>{wh.code} — {wh.name}</option>
                        ))}
                      </select>
                    </div>
                    <div className="field-col">
                      <label htmlFor="mv-item" className="field-label">Catalog Item</label>
                      <select id="mv-item" className="select-input" value={mvItemId} onChange={(e) => setMvItemId(e.target.value)} disabled={recording} required>
                        {itemOptions.map((item) => (
                          <option key={item.id} value={item.id}>{item.sku} — {item.name}{item.active ? "" : " (Inactive)"}</option>
                        ))}
                      </select>
                    </div>
                    <div className="field-col">
                      <label htmlFor="mv-type" className="field-label">Movement Type</label>
                      <select id="mv-type" className="select-input" value={mvType} onChange={(e) => setMvType(e.target.value as MovementType)} disabled={recording}>
                        {MOVEMENT_TYPES.map((mt) => (
                          <option key={mt} value={mt}>{mt}</option>
                        ))}
                      </select>
                    </div>
                    <div className="field-col">
                      <label htmlFor="mv-qty" className="field-label">Quantity (min 1)</label>
                      <input id="mv-qty" type="number" min={1} step={1} className="text-input tabular" value={mvQty} onChange={(e) => setMvQty(e.target.value)} disabled={recording} required />
                    </div>
                    <div className="field-col">
                      <label htmlFor="mv-reason" className="field-label">Reason (optional, max 500)</label>
                      <input id="mv-reason" type="text" className="text-input" maxLength={500} placeholder="e.g. Initial stock receipt" value={mvReason} onChange={(e) => setMvReason(e.target.value)} disabled={recording} />
                    </div>
                    {mvType === "OUTBOUND_DISPATCH" && (
                      <div className="field-col field-span-all">
                        <label className="checkbox-row">
                          <input type="checkbox" checked={mvFromReserved} onChange={(e) => setMvFromReserved(e.target.checked)} disabled={recording} />
                          <span>Deduct from reserved stock (<code>fromReserved</code>)</span>
                        </label>
                      </div>
                    )}
                  </div>
                  <div className="form-actions">
                    <button type="submit" className="btn btn-primary" disabled={recording}>
                      {recording ? "Posting..." : "Post Movement"}
                    </button>
                  </div>
                </form>
              )}
            </section>
          )}

          <section className="card" aria-label="Stock movement ledger">
            <div className="panel-header">
              <div>
                <h3>Movement Ledger</h3>
                <p>Audit history of all inbound, outbound, reservation, and adjustment movements.</p>
              </div>
              <div className="toolbar-group">
                <select className="select-input" aria-label="Filter movements by warehouse" value={movementWhFilter} onChange={(e) => { setMovementWhFilter(e.target.value); setMovementsPage(0); }}>
                  <option value="">All Warehouses</option>
                  {warehouseOptions.map((wh) => (
                    <option key={wh.id} value={wh.id}>{wh.code} — {wh.name}</option>
                  ))}
                </select>
                <button type="button" className="btn btn-secondary" disabled={movementsLoading} onClick={() => void loadMovements(movementsPage, movementWhFilter)}>
                  Refresh
                </button>
              </div>
            </div>

            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Ref #</th>
                    <th>Type</th>
                    <th>Warehouse</th>
                    <th>SKU / Item</th>
                    <th className="text-right">Qty</th>
                    <th className="text-right">Balance After</th>
                    <th>Performed By / At</th>
                  </tr>
                </thead>
                <tbody>
                  {movementsLoading && !movementsData ? (
                    <tr><td colSpan={7} className="empty-state">Loading stock movements...</td></tr>
                  ) : !movementsData || movementsData.items.length === 0 ? (
                    <tr><td colSpan={7} className="empty-state">No stock movements recorded yet.</td></tr>
                  ) : (
                    movementsData.items.map((m) => (
                      <tr key={m.id}>
                        <td>
                          <div className="mono">{m.referenceNumber}</div>
                          {m.reason && <div className="alert-message">{m.reason}</div>}
                        </td>
                        <td><span className={`pill ${movementPill(m.movementType)}`}>{m.movementType}</span></td>
                        <td className="mono">{m.warehouseCode}</td>
                        <td>
                          <div className="mono">{m.sku}</div>
                          <div className="muted-note">{m.itemName}</div>
                        </td>
                        <td className="text-right tabular"><strong>{formatInt(m.quantity)}</strong></td>
                        <td className="text-right tabular">{formatInt(m.balanceAfter)}</td>
                        <td>
                          <div className="mono">{m.performedBy}</div>
                          <div className="muted-note">{formatTime(m.occurredAt)}</div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {movementsData && (
              <div className="pagination-bar">
                <span>
                  Page <strong className="tabular">{movementsData.totalPages === 0 ? 0 : movementsData.page + 1}</strong> of{" "}
                  <strong className="tabular">{movementsData.totalPages}</strong> ·{" "}
                  <strong className="tabular">{formatInt(movementsData.totalElements)}</strong> total movement
                  {movementsData.totalElements === 1 ? "" : "s"}
                </span>
                <div className="pagination-controls">
                  <button type="button" className="btn btn-secondary btn-sm" disabled={movementsData.first || movementsLoading} onClick={() => setMovementsPage((p) => Math.max(0, p - 1))}>Previous</button>
                  <button type="button" className="btn btn-secondary btn-sm" disabled={movementsData.last || movementsLoading} onClick={() => setMovementsPage((p) => p + 1)}>Next</button>
                </div>
              </div>
            )}
          </section>
        </div>
      )}

      {tab === "warehouses" && (
        <WarehousesTab canManage={canManageMasterData} onFeedback={pushFeedback} onChanged={bumpLookups} />
      )}

      {tab === "items" && (
        <CatalogItemsTab canManage={canManageMasterData} onFeedback={pushFeedback} onChanged={bumpLookups} />
      )}
    </div>
  );
}
