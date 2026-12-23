import { env } from "./env";

export type QueryParams = Record<
  string,
  string | number | boolean | null | undefined
>;

export type AccessTokenProvider = () => Promise<string | undefined>;

let accessTokenProvider: AccessTokenProvider | null = null;

export function setAccessTokenProvider(
  provider: AccessTokenProvider | null
): void {
  accessTokenProvider = provider;
}

export interface ApiRequestOptions extends Omit<RequestInit, "headers" | "body"> {
  token?: string;
  params?: QueryParams;
  body?: unknown;
  correlationId?: string;
  headers?: Record<string, string>;
}

export class ApiError extends Error {
  readonly status: number;
  readonly body: string;

  constructor(status: number, body: string, message?: string, public readonly code?: string, public readonly correlationId?: string) {
    super(message ?? `API request failed with HTTP ${status}`);
    this.name = "ApiError";
    this.status = status;
    this.body = body;
  }
}

function buildUrl(path: string, params?: QueryParams): string {
  const normalized = path.startsWith("/") ? path : `/${path}`;
  const url = new URL(`${env.apiBaseUrl}${normalized}`);
  if (params) {
    for (const [key, value] of Object.entries(params)) {
      if (value !== undefined && value !== null && value !== "") {
        url.searchParams.set(key, String(value));
      }
    }
  }
  return url.toString();
}

export async function apiFetch<T>(
  path: string,
  options: ApiRequestOptions = {}
): Promise<T> {
  const { token, params, body, correlationId, headers, ...rest } = options;

  const requestHeaders: Record<string, string> = {
    "X-Correlation-Id": correlationId ?? crypto.randomUUID(),
    ...headers,
  };

  if (body !== undefined) {
    requestHeaders["Content-Type"] = "application/json";
  }

  const resolvedToken =
    token ?? (accessTokenProvider ? await accessTokenProvider() : undefined);

  if (resolvedToken) {
    requestHeaders.Authorization = `Bearer ${resolvedToken}`;
  }

  const response = await fetch(buildUrl(path, params), {
    ...rest,
    headers: requestHeaders,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (!response.ok) {
    const errorText = await response.text().catch(() => "");
    let message: string | undefined;
    let errorCode: string | undefined;
    try {
      const parsed = JSON.parse(errorText) as { message?: string; code?: string; errorCode?: string; error?: { code?: string } };
      errorCode = extractErrorCode(parsed);
      message = parsed.message;
    } catch {
      // keep raw status fallback
    }
    if (response.status === 401 && typeof window !== "undefined") {
      window.dispatchEvent(new CustomEvent("scwms:session-expired"));
    }
    const respCorrelationId = response.headers.get("X-Correlation-Id") ?? correlationId;
    throw new ApiError(response.status, errorText, message, errorCode, respCorrelationId);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

function extractErrorCode(payload: unknown): string | undefined {
  if (!payload || typeof payload !== 'object') return undefined;
  const record = payload as Record<string, unknown>;
  if (typeof record.code === 'string' && record.code.trim()) return record.code.trim();
  if (typeof record.errorCode === 'string' && record.errorCode.trim()) return record.errorCode.trim();
  if (record.error && typeof record.error === 'object') {
    const nested = record.error as Record<string, unknown>;
    if (typeof nested.code === 'string' && nested.code.trim()) return nested.code.trim();
  }
  return undefined;
}