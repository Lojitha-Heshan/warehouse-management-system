"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common";
import type {
  CreateWarehouseRequest,
  UpdateWarehouseRequest,
  WarehouseResponse,
  WarehouseStatus,
} from "@/types/inventory";

interface WarehousesTabProps {
  canManage: boolean;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
  onChanged: () => void;
}

const PAGE_SIZE = 10;

function formatInt(value: number): string {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value);
}

function formatTime(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(d);
}

function statusPill(status: WarehouseStatus): string {
  if (status === "ACTIVE") return "pill-ok";
  if (status === "MAINTENANCE") return "pill-warn";
  return "pill-neutral";
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) {
    return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  }
  return err instanceof Error ? err.message : fallback;
}

export function WarehousesTab({ canManage, onFeedback, onChanged }: WarehousesTabProps) {
  const formRef = useRef<HTMLElement | null>(null);
  const [statusFilter, setStatusFilter] = useState<"" | WarehouseStatus>("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<WarehouseResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const warehousesKey = `${page}|${statusFilter}`;
  const loading = manualLoading || loadedKey !== warehousesKey;

  const [editing, setEditing] = useState<WarehouseResponse | null>(null);
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [location, setLocation] = useState("");
  const [capacityUnits, setCapacityUnits] = useState("1000");
  const [status, setStatus] = useState<WarehouseStatus>("ACTIVE");
  const [saving, setSaving] = useState(false);

  const loadWarehouses = useCallback(
    async (targetPage: number, targetStatus: "" | WarehouseStatus, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setLoading(true);
      try {
        const res = await apiFetch<PageResponse<WarehouseResponse>>("/api/warehouses", {
          params: { page: targetPage, size: PAGE_SIZE, status: targetStatus || undefined },
          correlationId,
          signal,
        });
        setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load warehouses."), correlationId);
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
        const res = await apiFetch<PageResponse<WarehouseResponse>>("/api/warehouses", {
          params: { page, size: PAGE_SIZE, status: statusFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setData(res);
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load warehouses."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(warehousesKey);
      }
    })();
    return () => ctrl.abort();
  }, [page, statusFilter, warehousesKey, onFeedback]);

  function resetForm() {
    setEditing(null);
    setCode("");
    setName("");
    setLocation("");
    setCapacityUnits("1000");
    setStatus("ACTIVE");
  }

  function startEdit(wh: WarehouseResponse) {
    setEditing(wh);
    setCode(wh.code);
    setName(wh.name);
    setLocation(wh.location);
    setCapacityUnits(String(wh.capacityUnits));
    setStatus(wh.status);
    formRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const trimmedCode = code.trim();
    const trimmedName = name.trim();
    const trimmedLocation = location.trim();
    const cap = Number(capacityUnits);

    if ((!editing && !trimmedCode) || !trimmedName || !trimmedLocation) {
      onFeedback("danger", "Code, name, and location are required.");
      return;
    }
    if (!Number.isInteger(cap) || cap < 0) {
      onFeedback("danger", "Capacity units must be a whole number of 0 or greater.");
      return;
    }

    const correlationId = crypto.randomUUID();
    setSaving(true);
    try {
      if (editing) {
        const body: UpdateWarehouseRequest = {
          name: trimmedName,
          location: trimmedLocation,
          capacityUnits: cap,
          status,
        };
        const updated = await apiFetch<WarehouseResponse>(`/api/warehouses/${editing.id}`, {
          method: "PUT",
          body,
          correlationId,
        });
        onFeedback("ok", `Updated warehouse ${updated.code}.`, correlationId);
      } else {
        const body: CreateWarehouseRequest = {
          code: trimmedCode,
          name: trimmedName,
          location: trimmedLocation,
          capacityUnits: cap,
        };
        const created = await apiFetch<WarehouseResponse>("/api/warehouses", {
          method: "POST",
          body,
          correlationId,
        });
        onFeedback("ok", `Created warehouse ${created.code}.`, correlationId);
      }
      resetForm();
      onChanged();
      if (page !== 0 && !editing) {
        setPage(0);
      } else {
        await loadWarehouses(page, statusFilter);
      }
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to save warehouse."), correlationId);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="stack-lg">
      {canManage && (
        <section ref={formRef} className="card" aria-label="Warehouse form">
          <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
            <div>
              <h3>{editing ? `Edit Warehouse: ${editing.code}` : "Create Warehouse"}</h3>
              <p>
                {editing
                  ? "Update name, location, capacity, or operational status (code is immutable)."
                  : "Register a new storage facility in warehouse-inventory-service."}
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
                <label htmlFor="wh-code" className="field-label">Code (max 32)</label>
                <input
                  id="wh-code"
                  type="text"
                  className="text-input mono"
                  maxLength={32}
                  placeholder="e.g. WH-CMB-01"
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  disabled={saving || Boolean(editing)}
                  required
                />
              </div>
              <div className="field-col">
                <label htmlFor="wh-name" className="field-label">Name (max 150)</label>
                <input
                  id="wh-name"
                  type="text"
                  className="text-input"
                  maxLength={150}
                  placeholder="e.g. Colombo Central Hub"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  disabled={saving}
                  required
                />
              </div>
              <div className="field-col">
                <label htmlFor="wh-capacity" className="field-label">Capacity Units</label>
                <input
                  id="wh-capacity"
                  type="number"
                  min={0}
                  step={1}
                  className="text-input tabular"
                  value={capacityUnits}
                  onChange={(e) => setCapacityUnits(e.target.value)}
                  disabled={saving}
                  required
                />
              </div>
              <div className={`field-col ${editing ? "field-span-2" : "field-span-all"}`}>
                <label htmlFor="wh-location" className="field-label">Location (max 255)</label>
                <input
                  id="wh-location"
                  type="text"
                  className="text-input"
                  maxLength={255}
                  placeholder="e.g. Peliyagoda Industrial Zone, Colombo"
                  value={location}
                  onChange={(e) => setLocation(e.target.value)}
                  disabled={saving}
                  required
                />
              </div>
              {editing && (
                <div className="field-col">
                  <label htmlFor="wh-status" className="field-label">Status</label>
                  <select
                    id="wh-status"
                    className="select-input"
                    value={status}
                    onChange={(e) => setStatus(e.target.value as WarehouseStatus)}
                    disabled={saving}
                  >
                    <option value="ACTIVE">ACTIVE</option>
                    <option value="MAINTENANCE">MAINTENANCE</option>
                    <option value="INACTIVE">INACTIVE</option>
                  </select>
                </div>
              )}
            </div>
            <div className="form-actions">
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? "Saving..." : editing ? "Save Changes" : "Create Warehouse"}
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="card" aria-label="Warehouses list">
        <div className="panel-header">
          <div>
            <h3>Warehouses</h3>
            <p>All registered warehouse locations sorted by code.</p>
          </div>
          <div className="toolbar-group">
            <select
              className="select-input"
              aria-label="Filter warehouses by status"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as "" | WarehouseStatus);
                setPage(0);
              }}
            >
              <option value="">All Statuses</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="MAINTENANCE">MAINTENANCE</option>
              <option value="INACTIVE">INACTIVE</option>
            </select>
            <button
              type="button"
              className="btn btn-secondary"
              disabled={loading}
              onClick={() => void loadWarehouses(page, statusFilter)}
            >
              Refresh
            </button>
          </div>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Name</th>
                <th>Location</th>
                <th className="text-right">Capacity</th>
                <th>Status</th>
                <th>Updated</th>
                <th className="text-right">Action</th>
              </tr>
            </thead>
            <tbody>
              {loading && !data ? (
                <tr><td colSpan={7} className="empty-state">Loading warehouses...</td></tr>
              ) : !data || data.items.length === 0 ? (
                <tr><td colSpan={7} className="empty-state">No warehouses found.</td></tr>
              ) : (
                data.items.map((wh) => (
                  <tr key={wh.id}>
                    <td className="mono">{wh.code}</td>
                    <td><strong>{wh.name}</strong></td>
                    <td>{wh.location}</td>
                    <td className="text-right tabular">{formatInt(wh.capacityUnits)}</td>
                    <td><span className={`pill ${statusPill(wh.status)}`}>{wh.status}</span></td>
                    <td className="tabular">{formatTime(wh.updatedAt)}</td>
                    <td className="text-right">
                      {canManage ? (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => startEdit(wh)}>
                          Edit
                        </button>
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
              <strong className="tabular">{formatInt(data.totalElements)}</strong> total warehouse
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
