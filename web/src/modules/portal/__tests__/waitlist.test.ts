import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { http as mswHttp, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import { portalApi } from "../api";
import { ApiError, TOKEN_KEY } from "@/shared";
import type { WaitlistEntryVO } from "@/shared";

const server = setupServer();
beforeAll(() => server.listen());
afterEach(() => { server.resetHandlers(); localStorage.clear(); });
afterAll(() => server.close());

const BASE = "http://localhost:3000/api/v1";

function sampleEntry(over: Partial<WaitlistEntryVO> = {}): WaitlistEntryVO {
  return {
    id: "12", venueId: "2", venueName: "风雨操场羽毛球场 1 号", venueLocation: "东区体育馆 1 层",
    slotId: "60", bookingDate: "2026-12-29", startTime: "16:00:00", endTime: "18:00:00",
    peopleCount: 2, purpose: "羽毛球双打练习", status: "WAITING", position: 1, waitingCount: 2,
    promotedReservationId: null, statusReason: null,
    createdAt: "2026-12-29T15:00:00+08:00", updatedAt: "2026-12-29T15:00:00+08:00", ...over
  };
}

describe("满员候补 API 契约", () => {
  it("加入候补：POST /waitlists 携带时段、日期、人数与用途", async () => {
    localStorage.setItem(TOKEN_KEY, "student-token");
    let body: Record<string, unknown> = {};
    let auth = "";
    server.use(mswHttp.post(`${BASE}/waitlists`, async ({ request }) => {
      auth = request.headers.get("authorization") || "";
      body = (await request.json()) as Record<string, unknown>;
      return HttpResponse.json({ code: "OK", message: "success", traceId: "t1", data: sampleEntry() });
    }));
    const entry = await portalApi.joinWaitlist({ slotId: "60", bookingDate: "2026-12-29", peopleCount: 2, purpose: "羽毛球双打练习" });
    expect(auth).toBe("Bearer student-token");
    expect(body).toEqual({ slotId: "60", bookingDate: "2026-12-29", peopleCount: 2, purpose: "羽毛球双打练习" });
    expect(entry.status).toBe("WAITING");
    expect(entry.position).toBe(1);
    expect(entry.waitingCount).toBe(2);
  });

  it("我的候补：GET /waitlists/my 返回排队顺位与已递补的预约编号", async () => {
    localStorage.setItem(TOKEN_KEY, "t");
    server.use(mswHttp.get(`${BASE}/waitlists/my`, () => HttpResponse.json({
      code: "OK", message: "success", traceId: "t2",
      data: [sampleEntry(), sampleEntry({ id: "13", status: "PROMOTED", position: null, waitingCount: 0, promotedReservationId: "55" })]
    })));
    const list = await portalApi.myWaitlists();
    expect(list).toHaveLength(2);
    expect(list[0].status).toBe("WAITING");
    expect(list[0].position).toBe(1);
    expect(list[1].status).toBe("PROMOTED");
    expect(list[1].promotedReservationId).toBe("55");
  });

  it("取消候补：POST /waitlists/{id}/cancel 命中正确路径并回传已取消状态", async () => {
    localStorage.setItem(TOKEN_KEY, "t");
    let calledPath = "";
    server.use(mswHttp.post(`${BASE}/waitlists/12/cancel`, ({ request }) => {
      calledPath = new URL(request.url).pathname;
      return HttpResponse.json({ code: "OK", message: "success", traceId: "t3", data: sampleEntry({ status: "CANCELLED", position: null, waitingCount: 1, statusReason: "用户取消候补" }) });
    }));
    const entry = await portalApi.cancelWaitlist("12");
    expect(calledPath).toBe("/api/v1/waitlists/12/cancel");
    expect(entry.status).toBe("CANCELLED");
    expect(entry.position).toBeNull();
    expect(entry.statusReason).toBe("用户取消候补");
  });

  it("非满员时加入候补返回 409 WAITLIST_NOT_FULL", async () => {
    localStorage.setItem(TOKEN_KEY, "t");
    server.use(mswHttp.post(`${BASE}/waitlists`, () => HttpResponse.json(
      { code: "WAITLIST_NOT_FULL", message: "该时段还有名额，请直接预约", data: null, traceId: "t4" }, { status: 409 }
    )));
    await expect(portalApi.joinWaitlist({ slotId: "61", bookingDate: "2026-12-29", peopleCount: 1, purpose: "测试" }))
      .rejects.toMatchObject({ status: 409, code: "WAITLIST_NOT_FULL" } satisfies Partial<ApiError>);
  });
});
