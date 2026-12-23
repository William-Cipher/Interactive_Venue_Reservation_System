import axios, { type AxiosRequestConfig } from "axios";
import { ElMessage } from "element-plus";
import type { ApiEnvelope } from "./types";

export const TOKEN_KEY = "civrs.token";
export interface HttpOptions { idempotencyKey?: string; skipErrorToast?: boolean; signal?: AbortSignal; }
export interface HttpConfig extends AxiosRequestConfig { idempotencyKey?: string; skipErrorToast?: boolean; }

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public traceId: string = "",
    public fieldErrors?: Array<{ field: string; reason: string }>
  ) { super(message); this.name = "ApiError"; }
}

type UnauthorizedHandler = () => void;
let unauthorizedHandler: UnauthorizedHandler | null = null;
export function setUnauthorizedHandler(fn: UnauthorizedHandler) { unauthorizedHandler = fn; }

export function safeRedirect(value: unknown, fallback = "/"): string {
  if (typeof value !== "string") return fallback;
  if (!value.startsWith("/") || value.startsWith("//")) return fallback;
  return value;
}

export function normalizeHttpError(error: unknown): ApiError {
  if (error instanceof ApiError) return error;
  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? 0;
    const body = error.response?.data as Partial<ApiEnvelope<unknown>> | undefined;
    if (body && typeof body.code === "string") {
      return new ApiError(status, body.code, body.message || "请求失败", body.traceId || "", body.fieldErrors);
    }
    if (error.code === "ECONNABORTED" || !error.response) {
      return new ApiError(0, "NETWORK_ERROR", "网络连接异常或请求超时，请稍后重试", "");
    }
    return new ApiError(status, "HTTP_" + status, `请求失败（HTTP ${status}）`);
  }
  return new ApiError(0, "UNKNOWN_ERROR", "发生未知错误");
}

const raw = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL || "/api/v1", timeout: 15000, adapter: "fetch" });

raw.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) config.headers.set("Authorization", `Bearer ${token}`);
  return config;
});

raw.interceptors.response.use(
  (response) => response.data,
  (error) => {
    const apiErr = normalizeHttpError(error);
    const cfg = (error.config || {}) as HttpConfig;
    const url = String(cfg.url || "");
    const isAuthEndpoint = url.includes("/auth/login") || url.includes("/auth/register");
    if (apiErr.status === 401 && !isAuthEndpoint) {
      localStorage.removeItem(TOKEN_KEY);
      if (unauthorizedHandler) unauthorizedHandler();
    }
    if (!cfg.skipErrorToast && !(apiErr.status === 401 && isAuthEndpoint)) {
      ElMessage.error(apiErr.message);
    }
    return Promise.reject(apiErr);
  }
);

export async function http<T = unknown>(config: HttpConfig, options: HttpOptions = {}): Promise<T> {
  const merged: HttpConfig = { ...config, ...options };
  const timeoutValue = merged.timeout ?? raw.defaults.timeout;
  const headers: Record<string, string> = { ...((merged.headers as Record<string, string>) || {}) };
  if (merged.idempotencyKey) headers["Idempotency-Key"] = merged.idempotencyKey;
  const result = await raw.request<ApiEnvelope<T>, ApiEnvelope<T>>({
    ...merged,
    timeout: timeoutValue,
    headers,
    signal: merged.signal
  });
  return result.data as T;
}
