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

  constructor(status: number, body: string, message?: string) {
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
    try {
      const parsed = JSON.parse(errorText) as { message?: string };
      message = parsed.message;
    } catch {
      // keep raw status fallback
    }
    throw new ApiError(response.status, errorText, message);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
