export type OrderStatus =
  | "PENDING"
  | "RESERVED"
  | "DISPATCHED"
  | "DELIVERED"
  | "CANCELLED";

export type ShipmentStatus =
  | "DISPATCHED"
  | "IN_TRANSIT"
  | "DELIVERED";

export interface CreateOrderLineRequest {
  itemId: string;
  sku: string;
  itemName: string;
  quantity: number;
  unitPrice?: number;
}

export interface CreateOrderRequest {
  orderNumber: string;
  customerName: string;
  customerEmail?: string;
  shippingAddress: string;
  warehouseId: string;
  notes?: string;
  lines: CreateOrderLineRequest[];
}

export interface OrderLineResponse {
  id: string;
  itemId: string;
  sku: string;
  itemName: string;
  quantity: number;
  unitPrice: number | string | null;
  lineTotal: number | string | null;
}

export interface CustomerOrderResponse {
  id: string;
  orderNumber: string;
  customerName: string;
  customerEmail: string | null;
  shippingAddress: string;
  warehouseId: string;
  status: OrderStatus;
  totalAmount: number | string | null;
  notes: string | null;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  lines: OrderLineResponse[];
}

export interface DispatchOrderRequest {
  shipmentNumber: string;
  carrier: string;
  trackingNumber: string;
}

export interface ShipmentResponse {
  id: string;
  shipmentNumber: string;
  orderId: string;
  orderNumber: string;
  customerName: string;
  shippingAddress: string;
  carrier: string;
  trackingNumber: string;
  status: ShipmentStatus;
  dispatchedBy: string;
  dispatchedAt: string;
  deliveredAt: string | null;
}

export interface UpdateShipmentStatusRequest {
  status: ShipmentStatus;
}
