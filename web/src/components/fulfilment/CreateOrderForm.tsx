"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type {
  CreateOrderLineRequest,
  CreateOrderRequest,
  CustomerOrderResponse,
} from "@/types/fulfilment";
import type { CatalogItemResponse, WarehouseResponse } from "@/types/inventory";

interface CreateOrderFormProps {
  warehouses: WarehouseResponse[];
  catalogItems: CatalogItemResponse[];
  onSaved: (order: CustomerOrderResponse, correlationId: string) => void;
  onCancel: () => void;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
}

interface LineDraft {
  key: string;
  itemId: string;
  sku: string;
  itemName: string;
  quantity: string;
  unitPrice: string;
}

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const PRICE_RE = /^\d+(\.\d{1,2})?$/;

function emptyLine(): LineDraft {
  return { key: crypto.randomUUID(), itemId: "", sku: "", itemName: "", quantity: "1", unitPrice: "" };
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function CreateOrderForm({
  warehouses,
  catalogItems,
  onSaved,
  onCancel,
  onFeedback,
}: CreateOrderFormProps) {
  const [orderNumber, setOrderNumber] = useState("");
  const [customerName, setCustomerName] = useState("");
  const [customerEmail, setCustomerEmail] = useState("");
  const [shippingAddress, setShippingAddress] = useState("");
  const [warehouseId, setWarehouseId] = useState("");
  const [notes, setNotes] = useState("");
  const [lines, setLines] = useState<LineDraft[]>([emptyLine()]);
  const [saving, setSaving] = useState(false);

  const itemById = useMemo(() => {
    const map = new Map<string, CatalogItemResponse>();
    for (const item of catalogItems) map.set(item.id, item);
    return map;
  }, [catalogItems]);

  useEffect(() => {
    if (!warehouseId && warehouses.length > 0) {
      setWarehouseId(warehouses[0].id);
    }
  }, [warehouseId, warehouses]);

  const estimatedTotal = useMemo(
    () => lines.reduce((sum, l) => sum + (Number(l.quantity) || 0) * (Number(l.unitPrice) || 0), 0),
    [lines]
  );

  function selectCatalogItem(key: string, nextItemId: string) {
    const match = itemById.get(nextItemId);
    setLines((prev) =>
      prev.map((row) => {
        if (row.key !== key) return row;
        if (!match) return { ...row, itemId: nextItemId };
        const cost = Number(match.unitCost);
        return {
          ...row,
          itemId: match.id,
          sku: match.sku,
          itemName: match.name,
          unitPrice: match.unitCost !== null && match.unitCost !== undefined && Number.isFinite(cost) ? cost.toFixed(2) : row.unitPrice,
        };
      })
    );
  }

  function updateLine(key: string, patch: Partial<LineDraft>) {
    setLines((prev) => prev.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const oNum = orderNumber.trim();
    const cName = customerName.trim();
    const addr = shippingAddress.trim();
    const wh = warehouseId.trim();

    if (!oNum || !cName || !addr || !UUID_RE.test(wh)) {
      onFeedback("danger", "Order number, customer name, shipping address, and a valid warehouse UUID are required.");
      return;
    }

    const parsedLines: CreateOrderLineRequest[] = [];
    for (const row of lines) {
      const id = row.itemId.trim();
      const sku = row.sku.trim();
      const name = row.itemName.trim();
      const qty = Number(row.quantity);
      const priceText = row.unitPrice.trim();

      if (!UUID_RE.test(id)) {
        onFeedback("danger", "Each line must reference a valid catalog item UUID.");
        return;
      }
      if (!sku || !name) {
        onFeedback("danger", "Each line requires a SKU and item name.");
        return;
      }
      if (!Number.isInteger(qty) || qty < 1) {
        onFeedback("danger", `Quantity for ${sku} must be a whole number >= 1.`);
        return;
      }
      if (priceText && !PRICE_RE.test(priceText)) {
        onFeedback("danger", `Unit price for ${sku} must be a non-negative amount (up to 2 decimals).`);
        return;
      }

      parsedLines.push({
        itemId: id,
        sku,
        itemName: name,
        quantity: qty,
        unitPrice: priceText ? Number(priceText) : undefined,
      });
    }

    const body: CreateOrderRequest = {
      orderNumber: oNum,
      customerName: cName,
      customerEmail: customerEmail.trim() || undefined,
      shippingAddress: addr,
      warehouseId: wh,
      notes: notes.trim() || undefined,
      lines: parsedLines,
    };

    const correlationId = crypto.randomUUID();
    setSaving(true);
    try {
      const created = await apiFetch<CustomerOrderResponse>("/api/orders", {
        method: "POST",
        body,
        correlationId,
      });
      onSaved(created, correlationId);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to create customer order."), correlationId);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="card" aria-label="Create customer order">
      <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
        <div>
          <h3>Create Customer Order</h3>
          <p>Register a pending outbound order against a warehouse and catalog items.</p>
        </div>
        <button type="button" className="btn btn-secondary btn-sm" onClick={onCancel}>Cancel</button>
      </div>

      <form onSubmit={(e) => void handleSubmit(e)}>
        <div className="form-grid">
          <div className="field-col">
            <label htmlFor="ord-num" className="field-label">Order Number (max 40)</label>
            <input id="ord-num" type="text" className="text-input mono" maxLength={40} placeholder="e.g. ORD-2026-001" value={orderNumber} onChange={(e) => setOrderNumber(e.target.value)} disabled={saving} required />
          </div>
          <div className="field-col">
            <label htmlFor="ord-cust" className="field-label">Customer Name</label>
            <input id="ord-cust" type="text" className="text-input" maxLength={150} placeholder="e.g. Acme Hardware Pvt Ltd" value={customerName} onChange={(e) => setCustomerName(e.target.value)} disabled={saving} required />
          </div>
          <div className="field-col">
            <label htmlFor="ord-email" className="field-label">Customer Email (optional)</label>
            <input id="ord-email" type="email" className="text-input" maxLength={150} placeholder="buyer@customer.lk" value={customerEmail} onChange={(e) => setCustomerEmail(e.target.value)} disabled={saving} />
          </div>
          <div className="field-col">
            <label htmlFor="ord-wh" className="field-label">Fulfilment Warehouse</label>
            {warehouses.length > 0 ? (
              <select id="ord-wh" className="select-input" value={warehouseId} onChange={(e) => setWarehouseId(e.target.value)} disabled={saving} required>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id}>{w.code} — {w.name}</option>
                ))}
              </select>
            ) : (
              <input id="ord-wh" type="text" className="text-input mono" placeholder="Warehouse UUID" value={warehouseId} onChange={(e) => setWarehouseId(e.target.value)} disabled={saving} required />
            )}
          </div>
          <div className="field-col field-span-2">
            <label htmlFor="ord-addr" className="field-label">Shipping Address (max 500)</label>
            <input id="ord-addr" type="text" className="text-input" maxLength={500} placeholder="No. 14 Galle Road, Colombo 03" value={shippingAddress} onChange={(e) => setShippingAddress(e.target.value)} disabled={saving} required />
          </div>
          <div className="field-col field-span-all">
            <label htmlFor="ord-notes" className="field-label">Notes (optional, max 500)</label>
            <input id="ord-notes" type="text" className="text-input" maxLength={500} placeholder="Delivery window or handling notes" value={notes} onChange={(e) => setNotes(e.target.value)} disabled={saving} />
          </div>
        </div>

        <div className="line-editor-wrap">
          <div className="panel-header" style={{ marginBottom: "0.6rem" }}>
            <h4>Order Lines</h4>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setLines((p) => [...p, emptyLine()])} disabled={saving}>+ Add Line</button>
          </div>
          {lines.map((row, idx) => (
            <div key={row.key} className="line-editor-row">
              <div className="field-col" style={{ minWidth: 0 }}>
                {idx === 0 && <span className="field-label">{catalogItems.length > 0 ? "Catalog Item" : "Item UUID"}</span>}
                {catalogItems.length > 0 ? (
                  <select className="select-input" style={{ width: "100%" }} value={row.itemId} onChange={(e) => selectCatalogItem(row.key, e.target.value)} disabled={saving} required>
                    <option value="">Select item...</option>
                    {catalogItems.map((it) => (
                      <option key={it.id} value={it.id}>{it.sku} — {it.name}</option>
                    ))}
                  </select>
                ) : (
                  <input type="text" className="text-input mono" placeholder="Item UUID" value={row.itemId} onChange={(e) => updateLine(row.key, { itemId: e.target.value })} disabled={saving} required />
                )}
              </div>
              <div className="field-col" style={{ minWidth: 0 }}>
                {idx === 0 && <span className="field-label">Item Name</span>}
                <input type="text" className="text-input" maxLength={150} placeholder="Auto-filled from item" value={row.itemName} onChange={(e) => updateLine(row.key, { itemName: e.target.value })} disabled={saving} required />
              </div>
              <div className="field-col" style={{ minWidth: 0 }}>
                {idx === 0 && <span className="field-label">Qty</span>}
                <input type="number" min={1} step={1} className="text-input tabular" value={row.quantity} onChange={(e) => updateLine(row.key, { quantity: e.target.value })} disabled={saving} required />
              </div>
              <div className="field-col" style={{ minWidth: 0 }}>
                {idx === 0 && <span className="field-label">Unit Price</span>}
                <input type="number" min={0} step="0.01" className="text-input tabular" placeholder="0.00" value={row.unitPrice} onChange={(e) => updateLine(row.key, { unitPrice: e.target.value })} disabled={saving} />
              </div>
              <button type="button" className="btn btn-secondary btn-sm" disabled={saving || lines.length === 1} onClick={() => setLines((p) => p.filter((x) => x.key !== row.key))}>Remove</button>
              {catalogItems.length === 0 && (
                <input type="text" className="text-input mono field-span-all" maxLength={64} placeholder="SKU (e.g. SKU-VALVE-100)" value={row.sku} onChange={(e) => updateLine(row.key, { sku: e.target.value })} disabled={saving} required />
              )}
            </div>
          ))}
        </div>

        <div className="form-actions" style={{ justifyContent: "space-between" }}>
          <span className="muted-note">
            Estimated total: <strong className="tabular">{estimatedTotal.toFixed(2)}</strong>
          </span>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? "Creating..." : "Create Order"}
          </button>
        </div>
      </form>
    </section>
  );
}
