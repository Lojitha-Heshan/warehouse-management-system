export type AlertSeverity = "INFO" | "WARNING" | "CRITICAL";

export type AlertStatus = "OPEN" | "ACKNOWLEDGED" | "RESOLVED";

export interface LowStockItemAlertDto {
  warehouseId: string;
  warehouseCode: string;
  itemId: string;
  sku: string;
  itemName: string;
  availableQty: number;
  reorderLevel: number;
}

export interface SupplyChainOverviewResponse {
  totalWarehouses: number;
  activeSkus: number;
  lowStockCount: number;
  totalStockValue: number | string;
  openPurchaseOrders: number;
  pendingCustomerOrders: number;
  dispatchedOrders: number;
  openOperationalAlerts: number;
  lowStockItems: LowStockItemAlertDto[];
  degradedServices: string[];
  generatedAt: string;
}

export interface OperationalAlertResponse {
  id: string;
  alertType: string;
  severity: AlertSeverity;
  sourceService: string;
  referenceKey: string;
  title: string;
  message: string;
  status: AlertStatus;
  acknowledgedBy: string | null;
  acknowledgedAt: string | null;
  createdAt: string;
}

export interface KpiSnapshotResponse {
  id: string;
  snapshotLabel: string;
  totalWarehouses: number;
  activeSkus: number;
  lowStockCount: number;
  totalStockValue: number | string;
  openPurchaseOrders: number;
  pendingCustomerOrders: number;
  dispatchedOrders: number;
  capturedBy: string;
  capturedAt: string;
}

export interface CaptureSnapshotRequest {
  snapshotLabel: string;
}
