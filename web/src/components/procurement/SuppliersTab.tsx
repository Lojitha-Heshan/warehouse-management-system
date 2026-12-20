"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { ApiError, apiFetch } from "@/lib/api-client";
import {
  normalizeSpringPage,
  type CreateSupplierRequest,
  type NormalizedPage,
  type SupplierResponse,
  type SupplierStatus,
  type UpdateSupplierRequest,
} from "@/types/procurement";

interface SuppliersTabProps {
  canWrite: boolean;
  canChangeStatus: boolean;
  onFeedback: (tone: "ok" | "danger", text: string, correlationId?: string) => void;
  onChanged: () => void;
}

const PAGE_SIZE = 10;
const CODE_RE = /^[A-Za-z0-9_-]+$/;

function statusPill(status: SupplierStatus): string {
  if (status === "ACTIVE") return "pill-ok";
  if (status === "SUSPENDED") return "pill-danger";
  return "pill-neutral";
}

function extractError(err: unknown, fallback: string): string {
  if (err instanceof ApiError) return `HTTP ${err.status}: ${err.message || err.body || fallback}`;
  return err instanceof Error ? err.message : fallback;
}

export function SuppliersTab({ canWrite, canChangeStatus, onFeedback, onChanged }: SuppliersTabProps) {
  const formRef = useRef<HTMLElement | null>(null);
  const [statusFilter, setStatusFilter] = useState<"" | SupplierStatus>("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<NormalizedPage<SupplierResponse> | null>(null);
  const [manualLoading, setLoading] = useState(false);
  const [loadedKey, setLoadedKey] = useState("");
  const suppliersKey = `${page}|${statusFilter}`;
  const loading = manualLoading || loadedKey !== suppliersKey;
  const [saving, setSaving] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);

  const [editing, setEditing] = useState<SupplierResponse | null>(null);
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [contactEmail, setContactEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [address, setAddress] = useState("");

  const loadSuppliers = useCallback(
    async (targetPage: number, targetStatus: "" | SupplierStatus, signal?: AbortSignal) => {
      const correlationId = crypto.randomUUID();
      setLoading(true);
      try {
        const raw = await apiFetch<unknown>("/api/suppliers", {
          params: { page: targetPage, size: PAGE_SIZE, status: targetStatus || undefined },
          correlationId,
          signal,
        });
        setData(normalizeSpringPage<SupplierResponse>(raw));
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load suppliers."), correlationId);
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
        const raw = await apiFetch<unknown>("/api/suppliers", {
          params: { page, size: PAGE_SIZE, status: statusFilter || undefined },
          correlationId,
          signal: ctrl.signal,
        });
        if (!ctrl.signal.aborted) setData(normalizeSpringPage<SupplierResponse>(raw));
      } catch (err: unknown) {
        if (err instanceof Error && err.name === "AbortError") return;
        onFeedback("danger", extractError(err, "Failed to load suppliers."), correlationId);
      } finally {
        if (!ctrl.signal.aborted) setLoadedKey(suppliersKey);
      }
    })();
    return () => ctrl.abort();
  }, [page, statusFilter, suppliersKey, onFeedback]);

  function resetForm() {
    setEditing(null);
    setCode("");
    setName("");
    setContactEmail("");
    setPhone("");
    setAddress("");
  }

  function startEdit(s: SupplierResponse) {
    setEditing(s);
    setCode(s.code);
    setName(s.name);
    setContactEmail(s.contactEmail);
    setPhone(s.phone ?? "");
    setAddress(s.address ?? "");
    formRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const c = code.trim();
    const n = name.trim();
    const email = contactEmail.trim();
    if (!editing && !CODE_RE.test(c)) {
      onFeedback("danger", "Supplier code may only contain letters, numbers, hyphens, and underscores.");
      return;
    }
    if (!n || !email) {
      onFeedback("danger", "Supplier name and contact email are required.");
      return;
    }

    const correlationId = crypto.randomUUID();
    setSaving(true);
    try {
      if (editing) {
        const body: UpdateSupplierRequest = {
          name: n,
          contactEmail: email,
          phone: phone.trim() || undefined,
          address: address.trim() || undefined,
        };
        const updated = await apiFetch<SupplierResponse>(`/api/suppliers/${editing.id}`, {
          method: "PUT",
          body,
          correlationId,
        });
        onFeedback("ok", `Updated supplier ${updated.code}.`, correlationId);
      } else {
        const body: CreateSupplierRequest = {
          code: c,
          name: n,
          contactEmail: email,
          phone: phone.trim() || undefined,
          address: address.trim() || undefined,
        };
        const created = await apiFetch<SupplierResponse>("/api/suppliers", {
          method: "POST",
          body,
          correlationId,
        });
        onFeedback("ok", `Created supplier ${created.code}.`, correlationId);
      }
      resetForm();
      onChanged();
      if (page !== 0 && !editing) setPage(0);
      else await loadSuppliers(page, statusFilter);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to save supplier."), correlationId);
    } finally {
      setSaving(false);
    }
  }

  async function handleStatusChange(supplier: SupplierResponse, nextStatus: SupplierStatus) {
    if (supplier.status === nextStatus) return;
    const correlationId = crypto.randomUUID();
    setBusyId(supplier.id);
    try {
      const updated = await apiFetch<SupplierResponse>(`/api/suppliers/${supplier.id}/status`, {
        method: "PATCH",
        params: { status: nextStatus },
        correlationId,
      });
      onFeedback("ok", `Supplier ${updated.code} status changed to ${updated.status}.`, correlationId);
      onChanged();
      await loadSuppliers(page, statusFilter);
    } catch (err: unknown) {
      onFeedback("danger", extractError(err, "Failed to update supplier status."), correlationId);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="stack-lg">
      {canWrite && (
        <section ref={formRef} className="card" aria-label="Supplier form">
          <div className="panel-header" style={{ marginBottom: "0.85rem" }}>
            <div>
              <h3>{editing ? `Edit Supplier: ${editing.code}` : "Create Supplier"}</h3>
              <p>{editing ? "Update contact details (code is immutable)." : "Register a new vendor in procurement-service."}</p>
            </div>
            {editing && (
              <button type="button" className="btn btn-secondary btn-sm" onClick={resetForm}>Cancel Edit</button>
            )}
          </div>
          <form onSubmit={(e) => void handleSubmit(e)}>
            <div className="form-grid">
              <div className="field-col">
                <label htmlFor="sup-code" className="field-label">Code (max 32)</label>
                <input id="sup-code" type="text" className="text-input mono" maxLength={32} placeholder="e.g. SUP-LANKA-01" value={code} onChange={(e) => setCode(e.target.value)} disabled={saving || Boolean(editing)} required />
              </div>
              <div className="field-col">
                <label htmlFor="sup-name" className="field-label">Name (max 150)</label>
                <input id="sup-name" type="text" className="text-input" maxLength={150} placeholder="e.g. Lanka Industrial Supplies" value={name} onChange={(e) => setName(e.target.value)} disabled={saving} required />
              </div>
              <div className="field-col">
                <label htmlFor="sup-email" className="field-label">Contact Email</label>
                <input id="sup-email" type="email" className="text-input" maxLength={150} placeholder="orders@supplier.lk" value={contactEmail} onChange={(e) => setContactEmail(e.target.value)} disabled={saving} required />
              </div>
              <div className="field-col">
                <label htmlFor="sup-phone" className="field-label">Phone (optional)</label>
                <input id="sup-phone" type="text" className="text-input" maxLength={40} placeholder="+94 11 234 5678" value={phone} onChange={(e) => setPhone(e.target.value)} disabled={saving} />
              </div>
              <div className="field-col field-span-2">
                <label htmlFor="sup-addr" className="field-label">Address (optional)</label>
                <input id="sup-addr" type="text" className="text-input" maxLength={1000} placeholder="Colombo 03, Sri Lanka" value={address} onChange={(e) => setAddress(e.target.value)} disabled={saving} />
              </div>
            </div>
            <div className="form-actions">
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? "Saving..." : editing ? "Save Changes" : "Create Supplier"}
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="card" aria-label="Suppliers list">
        <div className="panel-header">
          <div>
            <h3>Suppliers</h3>
            <p>Approved vendor directory sorted by name.</p>
          </div>
          <div className="toolbar-group">
            <select className="select-input" aria-label="Filter suppliers by status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value as "" | SupplierStatus); setPage(0); }}>
              <option value="">All Statuses</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="INACTIVE">INACTIVE</option>
              <option value="SUSPENDED">SUSPENDED</option>
            </select>
            <button type="button" className="btn btn-secondary" disabled={loading} onClick={() => void loadSuppliers(page, statusFilter)}>Refresh</button>
          </div>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Supplier</th>
                <th>Contact</th>
                <th>Address</th>
                <th>Status</th>
                <th className="text-right">Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading && !data ? (
                <tr><td colSpan={6} className="empty-state">Loading suppliers...</td></tr>
              ) : !data || data.content.length === 0 ? (
                <tr><td colSpan={6} className="empty-state">No suppliers found.</td></tr>
              ) : (
                data.content.map((s) => (
                  <tr key={s.id}>
                    <td className="mono">{s.code}</td>
                    <td><strong>{s.name}</strong></td>
                    <td>
                      <div>{s.contactEmail}</div>
                      {s.phone && <div className="muted-note">{s.phone}</div>}
                    </td>
                    <td>{s.address || "—"}</td>
                    <td><span className={`pill ${statusPill(s.status)}`}>{s.status}</span></td>
                    <td className="text-right">
                      <div className="inline-actions">
                        {canChangeStatus && (
                          <select className="select-input" aria-label={`Status for ${s.code}`} value={s.status} disabled={busyId === s.id} onChange={(e) => void handleStatusChange(s, e.target.value as SupplierStatus)}>
                            <option value="ACTIVE">ACTIVE</option>
                            <option value="INACTIVE">INACTIVE</option>
                            <option value="SUSPENDED">SUSPENDED</option>
                          </select>
                        )}
                        {canWrite && (
                          <button type="button" className="btn btn-secondary btn-sm" onClick={() => startEdit(s)}>Edit</button>
                        )}
                        {!canWrite && !canChangeStatus && <span className="muted-note">—</span>}
                      </div>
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
              <strong className="tabular">{data.totalElements}</strong> total supplier{data.totalElements === 1 ? "" : "s"}
            </span>
            <div className="pagination-controls">
              <button type="button" className="btn btn-secondary btn-sm" disabled={data.first || loading} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</button>
              <button type="button" className="btn btn-secondary btn-sm" disabled={data.last || loading} onClick={() => setPage((p) => p + 1)}>Next</button>
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
