export type SupplierStatus = "ACTIVE" | "INACTIVE" | "SUSPENDED";

export type PurchaseOrderStatus =
  | "DRAFT"
  | "SUBMITTED"
  | "APPROVED"
  | "PARTIALLY_RECEIVED"
  | "RECEIVED"
  | "CANCELLED";

export interface NormalizedPage<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export function normalizeSpringPage<T>(raw: unknown): NormalizedPage<T> {
  const obj = (raw ?? {}) as Record<string, unknown>;
  const content = Array.isArray(obj.content) ? (obj.content as T[]) : [];
  const nested =
    obj.page && typeof obj.page === "object"
      ? (obj.page as Record<string, unknown>)
      : null;

  const num = (v: unknown, fallback: number) =>
    typeof v === "number" && Number.isFinite(v) ? v : fallback;

  const page = num(nested ? nested.number : obj.number, 0);
  const size = num(nested ? nested.size : obj.size, content.length || 10);
  const totalElements = num(
    nested ? nested.totalElements : obj.totalElements,
    content.length
  );
  const totalPages = num(
    nested ? nested.totalPages : obj.totalPages,
    totalElements === 0 ? 0 : Math.ceil(totalElements / Math.max(1, size))
  );
  const first = typeof obj.first === "boolean" ? obj.first : page <= 0;
  const last =
    typeof obj.last === "boolean"
      ? obj.last
      : totalPages === 0 || page >= totalPages - 1;

  return { content, page, size, totalElements, totalPages, first, last };
}

export interface SupplierResponse {
  id: string;
  code: string;
  name: string;
  contactEmail: string;
  phone: string | null;
  address: string | null;
  status: SupplierStatus;
  createdAt: string;
  updatedAt: string;
}

export interface CreateSupplierRequest {
  code: string;
  name: string;
  contactEmail: string;
  phone?: string;
  address?: string;
}

export interface UpdateSupplierRequest {
  name: string;
  contactEmail: string;
  phone?: string;
  address?: string;
}

export interface PurchaseOrderLineRequest {
  sku: string;
  productName: string;
  orderedQty: number;
  unitPrice: number;
}

export interface PurchaseOrderLineResponse {
  id: string;
  sku: string;
  productName: string;
  orderedQty: number;
  receivedQty: number;
  remainingQty: number;
  unitPrice: number | string;
  lineTotal: number | string;
}

export interface PurchaseOrderResponse {
  id: string;
  poNumber: string;
  supplierId: string;
  supplierCode: string;
  supplierName: string;
  warehouseId: string;
  status: PurchaseOrderStatus;
  expectedDeliveryDate: string | null;
  totalAmount: number | string;
  currency: string;
  notes: string | null;
  createdBy: string;
  approvedBy: string | null;
  createdAt: string;
  updatedAt: string;
  version: number | null;
  lines: PurchaseOrderLineResponse[];
}

export interface CreatePurchaseOrderRequest {
  poNumber: string;
  supplierId: string;
  warehouseId: string;
  expectedDeliveryDate?: string;
  currency?: string;
  notes?: string;
  lines: PurchaseOrderLineRequest[];
}

export interface UpdatePurchaseOrderRequest {
  expectedDeliveryDate?: string;
  currency?: string;
  notes?: string;
  lines: PurchaseOrderLineRequest[];
}

export interface ReceivePurchaseOrderRequest {
  grnNumber?: string;
  notes?: string;
  lines: { sku: string; receivedQty: number }[];
}
