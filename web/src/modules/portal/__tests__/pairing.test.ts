import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { http as mswHttp, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import { mount } from "@vue/test-utils";
import ElementPlus from "element-plus";
import { portalApi } from "../api";
import PairingCard from "../components/PairingCard.vue";
import { TOKEN_KEY, ApiError } from "@/shared";
import type { PairingCardVO } from "@/shared";

const server = setupServer();
beforeAll(() => server.listen());
afterEach(() => { server.resetHandlers(); localStorage.clear(); });
afterAll(() => server.close());

const BASE = "http://localhost:3000/api/v1";

function samplePost(over: Partial<PairingCardVO> = {}): PairingCardVO {
  return {
    id: "9", reservationId: "101", venueId: "3", venueName: "羽毛球馆 1 号场", slotId: "33",
    bookingDate: "2026-12-30", startTime: "19:00:00", endTime: "21:00:00",
    organizerId: "2", organizerName: "张*", currentPeople: 2, neededPeople: 2, joinedPeople: 0, remainingPeople: 2,
    skillLevel: "BEGINNER", description: "双打缺两位", status: "OPEN", myStatus: "NONE",
    version: 0, createdAt: "2026-12-29T10:00:00+08:00", ...over
  };
}

describe("场馆共享与临时拼场 API 契约", () => {
  it("提交预约时可携带拼场参数并透传幂等键", async () => {
    localStorage.setItem(TOKEN_KEY, "student-token");
    let seenKey = "";
    let seenBody: Record<string, unknown> = {};
    server.use(mswHttp.post(`${BASE}/reservations`, async ({ request }) => {
      seenKey = request.headers.get("Idempotency-Key") || "";
      seenBody = (await request.json()) as Record<string, unknown>;
      return HttpResponse.json({ code: "OK", message: "success", traceId: "t1", data: { id: "101", status: "PENDING", version: 0 } });
    }));
    await portalApi.createReservation({
      venueId: "3", slotId: "33", bookingDate: "2026-12-30", purpose: "羽毛球双打", peopleCount: 2,
      pairing: { currentPeople: 2, neededPeople: 2, skillLevel: "BEGINNER", description: "双打缺两位" }
    }, "11111111-1111-4111-8111-111111111111");
    expect(seenKey).toBe("11111111-1111-4111-8111-111111111111");
    expect((seenBody.pairing as { neededPeople: number }).neededPeople).toBe(2);
  });

  it("查看场地拼场列表时传递日期参数并返回列表", async () => {
    localStorage.setItem(TOKEN_KEY, "t");
    server.use(mswHttp.get(`${BASE}/venues/3/pairings`, ({ request }) => {
      expect(new URL(request.url).searchParams.get("bookingDate")).toBe("2026-12-30");
      return HttpResponse.json({ code: "OK", message: "success", traceId: "t2", data: [samplePost()] });
    }));
    const list = await portalApi.venuePairings("3", "2026-12-30");
    expect(list).toHaveLength(1);
    expect(list[0].remainingPeople).toBe(2);
  });

  it("加入拼场携带人数；满员 409 抛出 PAIRING_FULL", async () => {
    localStorage.setItem(TOKEN_KEY, "t");
    let mode: "ok" | "full" = "full";
    server.use(mswHttp.post(`${BASE}/pairings/9/join`, async ({ request }) => {
      const b = (await request.json()) as { peopleCount: number };
      if (mode === "full") return HttpResponse.json({ code: "PAIRING_FULL", message: "剩余招募名额不足", data: null, traceId: "t3" }, { status: 409 });
      return HttpResponse.json({ code: "OK", message: "success", traceId: "t4", data: samplePost({ joinedPeople: b.peopleCount, remainingPeople: 2 - b.peopleCount }) });
    }));
    await expect(portalApi.joinPairing("9", 1)).rejects.toMatchObject({ status: 409, code: "PAIRING_FULL" } satisfies Partial<ApiError>);
    mode = "ok";
    const after = await portalApi.joinPairing("9", 1);
    expect(after.joinedPeople).toBe(1);
    expect(after.remainingPeople).toBe(1);
  });

  it("发起人结束招募与我的拼场接口路径正确", async () => {
    localStorage.setItem(TOKEN_KEY, "t");
    server.use(
      mswHttp.post(`${BASE}/pairings/9/close`, () => HttpResponse.json({ code: "OK", message: "success", traceId: "t5", data: samplePost({ status: "CLOSED" }) })),
      mswHttp.get(`${BASE}/pairings/my`, () => HttpResponse.json({ code: "OK", message: "success", traceId: "t6", data: [samplePost({ myStatus: "ORGANIZER" })] }))
    );
    expect((await portalApi.closePairing("9")).status).toBe("CLOSED");
    const mine = await portalApi.myPairings();
    expect(mine[0].myStatus).toBe("ORGANIZER");
  });
});

describe("PairingCard 组件交互展示", () => {
  it("非发起人看到加入按钮与剩余人数，点击发出 join 事件", async () => {
    const wrapper = mount(PairingCard, { props: { post: samplePost() }, global: { plugins: [ElementPlus] } });
    expect(wrapper.text()).toContain("还差 2 人");
    expect(wrapper.text()).toContain("新手入门");
    const btns = wrapper.findAll("button");
    const joinBtn = btns.find((b) => b.text() === "加入拼场");
    expect(joinBtn).toBeTruthy();
    await joinBtn!.trigger("click");
    expect(wrapper.emitted("join")).toHaveLength(1);
    expect(wrapper.emitted("join")![0]).toEqual(["9", 1]);
  });

  it("发起人看到自己的标识与结束招募按钮；满员他人看到已满员", () => {
    const own = mount(PairingCard, { props: { post: samplePost({ myStatus: "ORGANIZER" }) }, global: { plugins: [ElementPlus] } });
    expect(own.text()).toContain("这是你发布的拼场");
    expect(own.text()).toContain("结束招募");
    const otherFull = mount(PairingCard, { props: { post: samplePost({ status: "FULL", remainingPeople: 0, joinedPeople: 2 }) }, global: { plugins: [ElementPlus] } });
    expect(otherFull.text()).toContain("已满员");
    expect(otherFull.text()).toContain("人数已满");
  });
});
