export type WarehouseStatus = "ACTIVE" | "INACTIVE" | "MAINTENANCE";

export type MovementType =
  | "INBOUND_RECEIPT"
  | "OUTBOUND_DISPATCH"
  | "RESERVE"
  | "RELEASE_RESERVATION"
  | "ADJUSTMENT_IN"
  | "ADJUSTMENT_OUT";

export interface WarehouseResponse {
  id: string;
  code: string;
  name: string;
  location: string;
  capacityUnits: number;
  status: WarehouseStatus;
  createdAt: string;
  updatedAt: string;
}

export interface CreateWarehouseRequest {
  code: string;
  name: string;
  location: string;
  capacityUnits: number;
}

export interface UpdateWarehouseRequest {
  name: string;
  location: string;
  capacityUnits: number;
  status?: WarehouseStatus;
}

export interface CatalogItemResponse {
  id: string;
  sku: string;
  name: string;
  description: string | null;
  category: string | null;
  unitOfMeasure: string | null;
  reorderLevel: number;
  unitCost: number | string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCatalogItemRequest {
  sku: string;
  name: string;
  description?: string;
  category?: string;
  unitOfMeasure?: string;
  reorderLevel?: number;
  unitCost?: number;
}

export interface UpdateCatalogItemRequest {
  name: string;
  description?: string;
  category?: string;
  unitOfMeasure?: string;
  reorderLevel?: number;
  unitCost?: number;
  active?: boolean;
}

export interface StockBalanceResponse {
  id: string;
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  itemId: string;
  sku: string;
  itemName: string;
  onHandQty: number;
  reservedQty: number;
  availableQty: number;
  reorderLevel: number;
  lowStock: boolean;
  updatedAt: string;
}

export interface StockMovementResponse {
  id: string;
  referenceNumber: string;
  warehouseId: string;
  warehouseCode: string;
  itemId: string;
  sku: string;
  itemName: string;
  movementType: MovementType;
  quantity: number;
  balanceAfter: number;
  reason: string | null;
  performedBy: string;
  occurredAt: string;
}

export interface RecordStockMovementRequest {
  referenceNumber: string;
  warehouseId: string;
  itemId: string;
  movementType: MovementType;
  quantity: number;
  fromReserved?: boolean;
  reason?: string;
}
