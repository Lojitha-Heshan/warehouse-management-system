export type NotificationChannel = "IN_APP" | "EMAIL" | "SMS" | "WEBHOOK";

export type NotificationSeverity = "INFO" | "WARNING" | "CRITICAL";

export type NotificationStatus = "PENDING" | "SENT" | "FAILED" | "READ";

export interface NotificationSummaryResponse {
  totalNotifications: number;
  pendingCount: number;
  sentCount: number;
  failedCount: number;
  readCount: number;
}

export interface NotificationResponse {
  id: string;
  channel: NotificationChannel;
  eventType: string;
  severity: NotificationSeverity;
  recipient: string;
  subject: string;
  body: string;
  sourceService: string;
  referenceKey: string | null;
  idempotencyKey: string | null;
  status: NotificationStatus;
  providerMessageId: string | null;
  errorMessage: string | null;
  sentAt: string | null;
  readAt: string | null;
  createdBy: string | null;
  createdAt: string;
}

export interface SendNotificationRequest {
  channel: NotificationChannel;
  eventType: string;
  severity: NotificationSeverity;
  recipient: string;
  subject: string;
  body: string;
  sourceService: string;
  referenceKey?: string;
  idempotencyKey?: string;
}
