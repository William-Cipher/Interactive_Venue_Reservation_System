import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import { http as mswHttp, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import { ApiError, http, setUnauthorizedHandler, TOKEN_KEY, safeRedirect } from "../api/http";

const server = setupServer();
beforeAll(() => server.listen());
afterEach(() => { server.resetHandlers(); localStorage.clear(); });
afterAll(() => server.close());

describe("shared http contract", () => {
  it("unwraps data envelope and injects JWT and idempotency header", async () => {
    localStorage.setItem(TOKEN_KEY, "test-jwt");
    let seenAuth = ""; let seenKey = "";
    server.use(mswHttp.post("http://localhost:3000/api/v1/reservations", ({ request }) => {
      seenAuth = request.headers.get("Authorization") || "";
      seenKey = request.headers.get("Idempotency-Key") || "";
      return HttpResponse.json({ code: "OK", message: "success", data: { id: "99", status: "PENDING" }, traceId: "t-1" });
    }));
    const data = await http<{ id: string; status: string }>({ method: "POST", url: "/reservations", data: { venueId: "1" }, idempotencyKey: "key-123", skipErrorToast: true });
    expect(data.id).toBe("99");
    expect(seenAuth).toBe("Bearer test-jwt");
    expect(seenKey).toBe("key-123");
  });

  it("throws structured ApiError on 409 SLOT_FULL", async () => {
    server.use(mswHttp.post("http://localhost:3000/api/v1/reservations", () =>
      HttpResponse.json({ code: "SLOT_FULL", message: "剩余名额不足", data: null, traceId: "trace-full" }, { status: 409 })
    ));
    await expect(http({ method: "POST", url: "/reservations", skipErrorToast: true })).rejects.toMatchObject({ status: 409, code: "SLOT_FULL", traceId: "trace-full" });
  });

  it("clears token and notifies router handler on 401", async () => {
    localStorage.setItem(TOKEN_KEY, "expired-token");
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    server.use(mswHttp.get("http://localhost:3000/api/v1/auth/me", () =>
      HttpResponse.json({ code: "UNAUTHORIZED", message: "expired", data: null, traceId: "t-401" }, { status: 401 })
    ));
    await expect(http({ url: "/auth/me", skipErrorToast: true })).rejects.toBeInstanceOf(ApiError);
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
    expect(handler).toHaveBeenCalledTimes(1);
    setUnauthorizedHandler(() => {});
  });

  it("blocks open-redirect targets", () => {
    expect(safeRedirect("//evil.example.com")).toBe("/");
    expect(safeRedirect("https://evil.example.com")).toBe("/");
    expect(safeRedirect("/reservations/12")).toBe("/reservations/12");
  });
});
