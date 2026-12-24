"use client";

import { useMemo, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { CatalogItemResponse, WarehouseResponse } from "@/types/inventory";
import type {
  CreatePurchaseOrderRequest,
  PurchaseOrderLineRequest,
  PurchaseOrderResponse,
  SupplierResponse,
  UpdatePurchaseOrderRequest,
} from "@/types/procurement";

interface PurchaseOrderFormProps {
  editing: PurchaseOrderResponse | null;
  suppliers: SupplierResponse[];
  warehouses: WarehouseResponse[];
  catalogItems: CatalogItemResponse[];
  onSaved: (po: PurchaseOrderResponse, correlationId: string, isEdit: boolean) => void;
  onCancel: () => void;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
}

interface LineDraft {
  key: string;
  sku: string;
  productName: string;
  orderedQty: string;
  unitPrice: string;
}

const PO_RE = /^[A-Za-z0-9_-]+$/;
const SKU_RE = /^[A-Za-z0-9._-]+$/;
const CUR_RE = /^[A-Za-z]{3}$/;
const PRICE_RE = /^\d{1,10}(\.\d{1,2})?$/;

function emptyLine(): LineDraft {
  return { key: crypto.randomUUID(), sku: "", productName: "", orderedQty: "1", unitPrice: "0.00" };
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function PurchaseOrderForm({
                                    editing,
                                    suppliers,
                                    warehouses,
                                    catalogItems,
                                    onSaved,
                                    onCancel,
                                    onFeedback,
                                  }: PurchaseOrderFormProps) {
  const [poNumber, setPoNumber] = useState(() => editing?.poNumber ?? "");
  const [selectedSupplierId, setSelectedSupplierId] = useState(() => editing?.supplierId ?? "");
  const [selectedWarehouseId, setSelectedWarehouseId] = useState(() => editing?.warehouseId ?? "");
  const [expectedDeliveryDate, setExpectedDeliveryDate] = useState(() => editing?.expectedDeliveryDate ?? "");
  const [currency, setCurrency] = useState(() => editing?.currency || "LKR");
  const [notes, setNotes] = useState(() => editing?.notes ?? "");
  const [lines, setLines] = useState<LineDraft[]>(() =>
      editing && editing.lines.length > 0
          ? editing.lines.map((l) => ({
            key: l.id || crypto.randomUUID(),
            sku: l.sku,
            productName: l.productName,
            orderedQty: String(l.orderedQty),
            unitPrice: String(l.unitPrice),
          }))
          : [emptyLine()]
  );

  const supplierId =
      selectedSupplierId ||
      suppliers.find((s) => s.status === "ACTIVE")?.id ||
      suppliers[0]?.id ||
      "";
  const warehouseId = selectedWarehouseId || warehouses[0]?.id || "";
  const [saving, setSaving] = useState(false);

  const itemBySku = useMemo(() => {
    const map = new Map<string, CatalogItemResponse>();
    for (const item of catalogItems) map.set(item.sku, item);
    return map;
  }, [catalogItems]);

  const estimatedTotal = useMemo(
      () => lines.reduce((sum, l) => sum + (Number(l.orderedQty) || 0) * (Number(l.unitPrice) || 0), 0),
      [lines]
  );

  function updateLine(key: string, patch: Partial<LineDraft>) {
    setLines((prev) =>
        prev.map((row) => {
          if (row.key !== key) return row;
          const next = { ...row, ...patch };
          if (patch.sku !== undefined) {
            const match = itemBySku.get(patch.sku.trim());
            if (match) {
              if (!row.productName.trim() || row.sku !== patch.sku) next.productName = match.name;
              if (match.unitCost !== null && match.unitCost !== undefined) next.unitPrice = Number(match.unitCost).toFixed(2);
            }
          }
          return next;
        })
    );
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const cur = currency.trim().toUpperCase();
    if (!editing && !PO_RE.test(poNumber.trim())) {
      onFeedback("danger", "PO number may only contain letters, numbers, hyphens, and underscores.");
      return;
    }
    if (!editing && (!supplierId || !warehouseId.trim())) {
      onFeedback("danger", "Supplier and warehouse are required.");
      return;
    }
    if (cur && !CUR_RE.test(cur)) {
      onFeedback("danger", "Currency must be a 3-letter ISO code (e.g., LKR, USD).");
      return;
    }

    const parsedLines: PurchaseOrderLineRequest[] = [];
    for (const row of lines) {
      const sku = row.sku.trim();
      const prod = row.productName.trim();
      const qty = Number(row.orderedQty);
      const priceText = row.unitPrice.trim();
      if (!SKU_RE.test(sku) || !prod) {
        onFeedback("danger", "Each line requires a valid SKU and product name.");
        return;
      }
      if (!Number.isInteger(qty) || qty < 1) {
        onFeedback("danger", `Ordered qty for ${sku} must be a whole number >= 1.`);
        return;
      }
      if (!PRICE_RE.test(priceText)) {
        onFeedback("danger", `Unit price for ${sku} must be a valid non-negative amount (up to 2 decimals).`);
        return;
      }
      parsedLines.push({ sku, productName: prod, orderedQty: qty, unitPrice: Number(priceText) });
    }

    const correlationId = crypto.randomUUID();
    setSaving(true);
    try {
      if (editing) {
        const body: UpdatePurchaseOrderRequest = {
          expectedDeliveryDate: expectedDeliveryDate || undefined,
          currency: cur || "LKR",
          notes: notes.trim() || undefined,
          lines: parsedLines,
        };
        const updated = await apiFetch<PurchaseOrderResponse>(`/api/purchase-orders/${editing.id}`, {
          method: "PUT",
          body,
          correlationId,
        });
        onSaved(updated, correlationId, true);
      } else {
        const body: CreatePurchaseOrderRequest = {
          poNumber: poNumber.trim(),
          supplierId,
          warehouseId: warehouseId.trim(),
          expectedDeliveryDate: expectedDeliveryDate || undefined,
          currency: cur || "LKR",
          notes: notes.trim() || undefined,
          lines: parsedLines,
        };
        const created = await apiFetch<PurchaseOrderResponse>("/api/purchase-orders", {
          method: "POST",
          body,
          correlationId,
        });
        onSaved(created, correlationId, false);
      }
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to save purchase order."), correlationId);
    } finally {
      setSaving(false);
    }
  }

  return (
      <section className="card" aria-label={editing ? "Edit draft purchase order" : "Create purchase order"}>
        <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
          <div>
            <h3>{editing ? `Edit Draft PO: ${editing.poNumber}` : "Create Draft Purchase Order"}</h3>
            <p>{editing ? "Modify delivery date, currency, notes, or line items." : "Pick a supplier, destination warehouse, and order lines."}</p>
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={onCancel}>Cancel</button>
        </div>

        <form onSubmit={(e) => void handleSubmit(e)}>
          <div className="form-grid">
            <div className="field-col">
              <label htmlFor="po-num" className="field-label">PO Number (max 40)</label>
              <input id="po-num" type="text" className="text-input mono" maxLength={40} placeholder="e.g. PO-2026-001" value={poNumber} onChange={(e) => setPoNumber(e.target.value)} disabled={saving || Boolean(editing)} required />
            </div>
            <div className="field-col">
              <label htmlFor="po-sup" className="field-label">Supplier</label>
              <select id="po-sup" className="select-input" value={supplierId} onChange={(e) => setSelectedSupplierId(e.target.value)} disabled={saving || Boolean(editing)} required>
                <option value="">Select supplier...</option>
                {suppliers.map((s) => (
                    <option key={s.id} value={s.id}>{s.code} — {s.name}{s.status === "ACTIVE" ? "" : ` (${s.status})`}</option>
                ))}
              </select>
            </div>
            <div className="field-col">
              <label htmlFor="po-wh" className="field-label">Warehouse</label>
              {warehouses.length > 0 ? (
                  <select id="po-wh" className="select-input" value={warehouseId} onChange={(e) => setSelectedWarehouseId(e.target.value)} disabled={saving || Boolean(editing)} required>
                    {warehouses.map((w) => (
                        <option key={w.id} value={w.id}>{w.code} — {w.name}</option>
                    ))}
                  </select>
              ) : (
                  <input id="po-wh" type="text" className="text-input mono" placeholder="Warehouse UUID" value={warehouseId} onChange={(e) => setSelectedWarehouseId(e.target.value)} disabled={saving || Boolean(editing)} required />
              )}
            </div>
            <div className="field-col">
              <label htmlFor="po-date" className="field-label">Expected Delivery</label>
              <input id="po-date" type="date" className="text-input" value={expectedDeliveryDate} onChange={(e) => setExpectedDeliveryDate(e.target.value)} disabled={saving} />
            </div>
            <div className="field-col">
              <label htmlFor="po-cur" className="field-label">Currency (ISO-3)</label>
              <input id="po-cur" type="text" className="text-input mono" maxLength={3} placeholder="LKR" value={currency} onChange={(e) => setCurrency(e.target.value.toUpperCase())} disabled={saving} />
            </div>
            <div className="field-col">
              <label htmlFor="po-notes" className="field-label">Notes (optional)</label>
              <input id="po-notes" type="text" className="text-input" maxLength={2000} placeholder="Delivery instructions" value={notes} onChange={(e) => setNotes(e.target.value)} disabled={saving} />
            </div>
          </div>

          <div className="line-editor-wrap">
            <div className="panel-header" style={{ marginBottom: "0.6rem" }}>
              <h4>Line Items</h4>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setLines((p) => [...p, emptyLine()])} disabled={saving}>+ Add Line</button>
            </div>
            <datalist id="po-sku-list">
              {catalogItems.map((it) => <option key={it.id} value={it.sku}>{it.name}</option>)}
            </datalist>
            {lines.map((row, idx) => (
                <div key={row.key} className="line-editor-row">
                  <div className="field-col">
                    {idx === 0 && <span className="field-label">SKU</span>}
                    <input list="po-sku-list" type="text" className="text-input mono" maxLength={64} placeholder="SKU-..." value={row.sku} onChange={(e) => updateLine(row.key, { sku: e.target.value })} disabled={saving} required />
                  </div>
                  <div className="field-col">
                    {idx === 0 && <span className="field-label">Product Name</span>}
                    <input type="text" className="text-input" maxLength={150} placeholder="Item name" value={row.productName} onChange={(e) => updateLine(row.key, { productName: e.target.value })} disabled={saving} required />
                  </div>
                  <div className="field-col">
                    {idx === 0 && <span className="field-label">Qty</span>}
                    <input type="number" min={1} step={1} className="text-input tabular" value={row.orderedQty} onChange={(e) => updateLine(row.key, { orderedQty: e.target.value })} disabled={saving} required />
                  </div>
                  <div className="field-col">
                    {idx === 0 && <span className="field-label">Unit Price</span>}
                    <input type="number" min={0} step="0.01" className="text-input tabular" value={row.unitPrice} onChange={(e) => updateLine(row.key, { unitPrice: e.target.value })} disabled={saving} required />
                  </div>
                  <button type="button" className="btn btn-secondary btn-sm" disabled={saving || lines.length === 1} onClick={() => setLines((p) => p.filter((x) => x.key !== row.key))}>Remove</button>
                </div>
            ))}
          </div>

          <div className="form-actions" style={{ justifyContent: "space-between" }}>
          <span className="muted-note">
            Estimated total: <strong className="tabular">{(currency || "LKR").toUpperCase()} {estimatedTotal.toFixed(2)}</strong>
          </span>
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? "Saving..." : editing ? "Save Draft Changes" : "Create Draft PO"}
            </button>
          </div>
        </form>
      </section>
  );
}