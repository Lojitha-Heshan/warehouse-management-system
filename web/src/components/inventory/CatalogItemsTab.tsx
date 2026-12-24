"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import { ITEM_CATEGORIES, ITEM_SUB_CATEGORIES, UNIT_OF_MEASURES } from "@/lib/constants";
import type { PageResponse } from "@/types/common";
import type {
  CatalogItemResponse,
  CreateCatalogItemRequest,
  UpdateCatalogItemRequest,
} from "@/types/inventory";

interface CatalogItemsTabProps {
  canManage: boolean;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
  onChanged: () => void;
}

const PAGE_SIZE = 10;
const CATEGORY_SEPARATOR = " > ";

function splitCategory(raw: string | null | undefined): { main: string; sub: string } {
  if (!raw) return { main: "", sub: "" };
  const idx = raw.indexOf(CATEGORY_SEPARATOR);
  if (idx === -1) return { main: raw.trim(), sub: "" };
  return {
    main: raw.slice(0, idx).trim(),
    sub: raw.slice(idx + CATEGORY_SEPARATOR.length).trim(),
  };
}

function combineCategory(main: string, sub: string): string {
  const m = main.trim();
  const s = sub.trim();
  if (m && s) return `${m}${CATEGORY_SEPARATOR}${s}`;
  return m || s;
}

function getSubCategoryOptions(main: string): readonly string[] {
  const trimmed = main.trim().toLowerCase();
  if (!trimmed) return [];
  const matchKey = Object.keys(ITEM_SUB_CATEGORIES).find((key) => key.toLowerCase() === trimmed);
  return matchKey ? ITEM_SUB_CATEGORIES[matchKey] : [];
}

function formatInt(value: number): string {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value);
}

function formatMoney(value: number | string | null): string {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return String(value);
  return new Intl.NumberFormat(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(num);
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) {
    return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  }
  return err instanceof Error ? err.message : fallback;
}

export function CatalogItemsTab({ canManage, onFeedback, onChanged }: CatalogItemsTabProps) {
  const formRef = useRef<HTMLElement | null>(null);
  const [activeOnly, setActiveOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<CatalogItemResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const itemsKey = `${page}|${activeOnly}`;
  const loading = manualLoading || loadedKey !== itemsKey;

  const [editing, setEditing] = useState<CatalogItemResponse | null>(null);
  const [sku, setSku] = useState("");
  const [name, setName] = useState("");
  const [mainCategory, setMainCategory] = useState("");
  const [subCategory, setSubCategory] = useState("");
  const [unitOfMeasure, setUnitOfMeasure] = useState("UNIT");
  const [reorderLevel, setReorderLevel] = useState("10");
  const [unitCost, setUnitCost] = useState("0.00");
  const [description, setDescription] = useState("");
  const [active, setActive] = useState(true);
  const [saving, setSaving] = useState(false);

  const subCategoryOptions = getSubCategoryOptions(mainCategory);

  const loadItems = useCallback(
      async (targetPage: number, onlyActive: boolean, signal?: AbortSignal) => {
        const correlationId = crypto.randomUUID();
        setLoading(true);
        try {
          const res = await apiFetch<PageResponse<CatalogItemResponse>>("/api/items", {
            params: { page: targetPage, size: PAGE_SIZE, activeOnly: onlyActive },
            correlationId,
            signal,
          });
          setData(res);
        } catch (err: unknown) {
          if (err instanceof Error && err.name === "AbortError") return;
          onFeedback("danger", extractError(err, "Failed to load catalog items."), correlationId);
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
        const res = await apiFetch<PageResponse<CatalogItemResponse>>("/api/items", {
          params: { page, size: PAGE_SIZE, activeOnly },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load catalog items."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(itemsKey);
      }
    })();
    return () => ctrl.abort();
  }, [page, activeOnly, itemsKey, onFeedback]);

  function resetForm() {
    setEditing(null);
    setSku("");
    setName("");
    setMainCategory("");
    setSubCategory("");
    setUnitOfMeasure("UNIT");
    setReorderLevel("10");
    setUnitCost("0.00");
    setDescription("");
    setActive(true);
  }

  function startEdit(item: CatalogItemResponse) {
    const { main, sub } = splitCategory(item.category);
    setEditing(item);
    setSku(item.sku);
    setName(item.name);
    setMainCategory(main);
    setSubCategory(sub);
    setUnitOfMeasure(item.unitOfMeasure ?? "");
    setReorderLevel(String(item.reorderLevel ?? 0));
    setUnitCost(item.unitCost === null || item.unitCost === undefined ? "" : String(item.unitCost));
    setDescription(item.description ?? "");
    setActive(item.active);
    formRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const trimmedSku = sku.trim();
    const trimmedName = name.trim();
    if ((!editing && !trimmedSku) || !trimmedName) {
      onFeedback("danger", "SKU and item name are required.");
      return;
    }

    const combinedCategory = combineCategory(mainCategory, subCategory);
    if (combinedCategory.length > 80) {
      onFeedback(
          "danger",
          "Combined Main Category and Sub-Category cannot exceed 80 characters."
      );
      return;
    }

    let parsedReorder: number | undefined;
    if (reorderLevel.trim() !== "") {
      const n = Number(reorderLevel);
      if (!Number.isInteger(n) || n < 0) {
        onFeedback("danger", "Reorder level must be a whole number of 0 or greater.");
        return;
      }
      parsedReorder = n;
    }

    let parsedCost: number | undefined;
    if (unitCost.trim() !== "") {
      const n = Number(unitCost);
      if (Number.isNaN(n) || n < 0) {
        onFeedback("danger", "Unit cost cannot be negative.");
        return;
      }
      parsedCost = n;
    }

    const commonFields = {
      name: trimmedName,
      description: description.trim() || undefined,
      category: combinedCategory || undefined,
      unitOfMeasure: unitOfMeasure.trim() || undefined,
      reorderLevel: parsedReorder,
      unitCost: parsedCost,
    };

    const correlationId = crypto.randomUUID();
    setSaving(true);
    try {
      if (editing) {
        const body: UpdateCatalogItemRequest = { ...commonFields, active };
        const updated = await apiFetch<CatalogItemResponse>(`/api/items/${editing.id}`, {
          method: "PUT",
          body,
          correlationId,
        });
        onFeedback("ok", `Updated catalog item ${updated.sku}.`, correlationId);
      } else {
        const body: CreateCatalogItemRequest = { sku: trimmedSku, ...commonFields };
        const created = await apiFetch<CatalogItemResponse>("/api/items", {
          method: "POST",
          body,
          correlationId,
        });
        onFeedback("ok", `Created catalog item ${created.sku}.`, correlationId);
      }
      resetForm();
      onChanged();
      if (page !== 0 && !editing) {
        setPage(0);
      } else {
        await loadItems(page, activeOnly);
      }
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to save catalog item."), correlationId);
    } finally {
      setSaving(false);
    }
  }

  return (
      <div className="stack-lg">
        {canManage && (
            <section ref={formRef} className="card" aria-label="Catalog item form">
              <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
                <div>
                  <h3>{editing ? `Edit Catalog Item: ${editing.sku}` : "Create Catalog Item"}</h3>
                  <p>
                    {editing
                        ? "Modify item details, reorder threshold, unit cost, or active flag (SKU is immutable)."
                        : "Register a new SKU in the product catalog."}
                  </p>
                </div>
                {editing && (
                    <button type="button" className="btn btn-secondary btn-sm" onClick={resetForm}>
                      Cancel Edit
                    </button>
                )}
              </div>

              <form onSubmit={(e) => void handleSubmit(e)}>
                <div className="form-grid">
                  <div className="field-col">
                    <label htmlFor="item-sku" className="field-label">SKU (max 64)</label>
                    <input
                        id="item-sku"
                        type="text"
                        className="text-input mono"
                        maxLength={64}
                        placeholder="e.g. SKU-ELC-302"
                        value={sku}
                        onChange={(e) => setSku(e.target.value)}
                        disabled={saving || Boolean(editing)}
                        required
                    />
                  </div>
                  <div className="field-col field-span-2">
                    <label htmlFor="item-name" className="field-label">Item Name (max 150)</label>
                    <input
                        id="item-name"
                        type="text"
                        className="text-input"
                        maxLength={150}
                        placeholder="e.g. ACL Earth Wire 2.5mm"
                        value={name}
                        onChange={(e) => setName(e.target.value)}
                        disabled={saving}
                        required
                    />
                  </div>
                  <div className="field-col">
                    <label htmlFor="item-category" className="field-label">Main Category</label>
                    <input
                        id="item-category"
                        type="text"
                        list="item-category-options"
                        className="text-input"
                        maxLength={80}
                        placeholder="Select or type main category..."
                        value={mainCategory}
                        onChange={(e) => setMainCategory(e.target.value)}
                        disabled={saving}
                    />
                    <datalist id="item-category-options">
                      {ITEM_CATEGORIES.map((cat) => (
                          <option key={cat} value={cat} />
                      ))}
                    </datalist>
                  </div>
                  <div className="field-col">
                    <label htmlFor="item-subcategory" className="field-label">Sub-Category (optional)</label>
                    <input
                        id="item-subcategory"
                        type="text"
                        list="item-subcategory-options"
                        className="text-input"
                        maxLength={80}
                        placeholder={
                          subCategoryOptions.length > 0
                              ? "Select or type sub-category..."
                              : "Type sub-category..."
                        }
                        value={subCategory}
                        onChange={(e) => setSubCategory(e.target.value)}
                        disabled={saving}
                    />
                    <datalist id="item-subcategory-options">
                      {subCategoryOptions.map((sub) => (
                          <option key={sub} value={sub} />
                      ))}
                    </datalist>
                  </div>
                  <div className="field-col">
                    <label htmlFor="item-uom" className="field-label">Unit of Measure (max 20)</label>
                    <input
                        id="item-uom"
                        type="text"
                        list="item-uom-options"
                        className="text-input"
                        maxLength={20}
                        placeholder="Select or type UoM..."
                        value={unitOfMeasure}
                        onChange={(e) => setUnitOfMeasure(e.target.value)}
                        disabled={saving}
                    />
                    <datalist id="item-uom-options">
                      {UNIT_OF_MEASURES.map((u) => (
                          <option key={u.value} value={u.value}>
                            {u.label}
                          </option>
                      ))}
                    </datalist>
                  </div>
                  <div className="field-col">
                    <label htmlFor="item-reorder" className="field-label">Reorder Level</label>
                    <input
                        id="item-reorder"
                        type="number"
                        min={0}
                        step={1}
                        className="text-input tabular"
                        value={reorderLevel}
                        onChange={(e) => setReorderLevel(e.target.value)}
                        disabled={saving}
                    />
                  </div>
                  <div className="field-col">
                    <label htmlFor="item-cost" className="field-label">Unit Cost (LKR)</label>
                    <input
                        id="item-cost"
                        type="number"
                        min={0}
                        step="0.01"
                        className="text-input tabular"
                        value={unitCost}
                        onChange={(e) => setUnitCost(e.target.value)}
                        disabled={saving}
                    />
                  </div>
                  <div className="field-col">
                    <label htmlFor="item-desc" className="field-label">Description</label>
                    <input
                        id="item-desc"
                        type="text"
                        className="text-input"
                        placeholder="Optional specifications or notes"
                        value={description}
                        onChange={(e) => setDescription(e.target.value)}
                        disabled={saving}
                    />
                  </div>
                  {editing && (
                      <div className="field-col field-span-all">
                        <label className="checkbox-row">
                          <input
                              type="checkbox"
                              checked={active}
                              onChange={(e) => setActive(e.target.checked)}
                              disabled={saving}
                          />
                          <span>Active catalog item</span>
                        </label>
                      </div>
                  )}
                </div>
                <div className="form-actions">
                  <button type="submit" className="btn btn-primary" disabled={saving}>
                    {saving ? "Saving..." : editing ? "Save Changes" : "Create Item"}
                  </button>
                </div>
              </form>
            </section>
        )}

        <section className="card" aria-label="Catalog items list">
          <div className="panel-header">
            <div>
              <h3>Catalog Items (SKUs)</h3>
              <p>Master product catalog sorted by SKU.</p>
            </div>
            <div className="toolbar-group">
              <label className="checkbox-row">
                <input
                    type="checkbox"
                    checked={activeOnly}
                    onChange={(e) => {
                      setActiveOnly(e.target.checked);
                      setPage(0);
                    }}
                />
                <span>Active only</span>
              </label>
              <button
                  type="button"
                  className="btn btn-secondary"
                  disabled={loading}
                  onClick={() => void loadItems(page, activeOnly)}
              >
                Refresh
              </button>
            </div>
          </div>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
              <tr>
                <th>SKU</th>
                <th>Name</th>
                <th>Category</th>
                <th>UoM</th>
                <th className="text-right">Reorder</th>
                <th className="text-right">Unit Cost</th>
                <th>Status</th>
                <th className="text-right">Action</th>
              </tr>
              </thead>
              <tbody>
              {loading && !data ? (
                  <tr><td colSpan={8} className="empty-state">Loading catalog items...</td></tr>
              ) : !data || data.items.length === 0 ? (
                  <tr><td colSpan={8} className="empty-state">No catalog items found.</td></tr>
              ) : (
                  data.items.map((item) => {
                    const { main, sub } = splitCategory(item.category);
                    return (
                        <tr key={item.id}>
                          <td className="mono">{item.sku}</td>
                          <td>
                            <strong>{item.name}</strong>
                            {item.description && <div className="alert-message">{item.description}</div>}
                          </td>
                          <td>
                            {!main && !sub ? (
                                "—"
                            ) : (
                                <>
                                  <strong>{main}</strong>
                                  {sub && <div className="muted-note">{sub}</div>}
                                </>
                            )}
                          </td>
                          <td className="mono">{item.unitOfMeasure || "—"}</td>
                          <td className="text-right tabular">{formatInt(item.reorderLevel)}</td>
                          <td className="text-right tabular">{formatMoney(item.unitCost)}</td>
                          <td>
                        <span className={`pill ${item.active ? "pill-ok" : "pill-neutral"}`}>
                          {item.active ? "ACTIVE" : "INACTIVE"}
                        </span>
                          </td>
                          <td className="text-right">
                            {canManage ? (
                                <button type="button" className="btn btn-secondary btn-sm" onClick={() => startEdit(item)}>
                                  Edit
                                </button>
                            ) : (
                                <span className="muted-note">—</span>
                            )}
                          </td>
                        </tr>
                    );
                  })
              )}
              </tbody>
            </table>
          </div>

          {data && (
              <div className="pagination-bar">
            <span>
              Page <strong className="tabular">{data.totalPages === 0 ? 0 : data.page + 1}</strong> of{" "}
              <strong className="tabular">{data.totalPages}</strong> ·{" "}
              <strong className="tabular">{formatInt(data.totalElements)}</strong> total SKU
              {data.totalElements === 1 ? "" : "s"}
            </span>
                <div className="pagination-controls">
                  <button type="button" className="btn btn-secondary btn-sm" disabled={data.first || loading} onClick={() => setPage((p) => Math.max(0, p - 1))}>
                    Previous
                  </button>
                  <button type="button" className="btn btn-secondary btn-sm" disabled={data.last || loading} onClick={() => setPage((p) => p + 1)}>
                    Next
                  </button>
                </div>
              </div>
          )}
        </section>
      </div>
  );
}