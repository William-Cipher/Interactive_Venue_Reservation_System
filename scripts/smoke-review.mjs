#!/usr/bin/env node
import { readFileSync } from "node:fs";

const base = process.env.SMOKE_BASE_URL || "http://localhost:8080/api/v1";
const stateFile = process.env.SMOKE_STATE_FILE || "smoke-state.json";
const state = JSON.parse(readFileSync(stateFile, "utf-8"));

async function req(method, path, body, token) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(base + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  return { status: res.status, body: await res.json() };
}
function assert(cond, msg) { if (!cond) throw new Error("REVIEW ASSERT FAILED: " + msg); }

const login = await req("POST", "/auth/login", { account: state.account, password: "User@123456" });
assert(login.status === 200 && login.body.code === "OK", "login for review phase");
const token = login.body.data.accessToken;

const path = `/reservations/${state.reservationId}`;
let detail;
for (let i = 0; i < 100; i++) {
  detail = (await req("GET", path, undefined, token)).body.data;
  if (detail?.status === "COMPLETED") break;
  assert(detail?.status === "CHECKED_IN", "unexpected state before completion");
  await new Promise(resolve => setTimeout(resolve, 1000));
}
assert(detail?.status === "COMPLETED" && detail.allowedActions.includes("CREATE_REVIEW"), "scheduler completed booking");
const admin = await req("POST", "/auth/login", {account:"admin", password:"Admin@123456"});
const stats = await req("GET", `/admin/stats/overview?from=${state.date}&to=${state.date}&venueId=${state.venueId}`, undefined, admin.body.data.accessToken);
assert(stats.body.data.statusCounts.COMPLETED === 2 && Math.abs(stats.body.data.completionRate - 2/3) < 0.001,
  "completion rate counts two finished and one cancelled, excludes future reservations");

const created = await req("POST", "/reviews", { reservationId: String(state.reservationId), rating: 5, content: "场地整洁、签到顺利，推荐！" }, token);
assert(created.status === 200 && created.body.code === "OK", `create review after COMPLETED failed: ${JSON.stringify(created.body)}`);

const venue = await req("GET", `/venues/${state.venueId}`, undefined, token);
assert(venue.status === 200, "venue detail for rating summary");
assert(venue.body.data.ratingSummary.reviewCount >= 1 && venue.body.data.ratingSummary.avgRating >= 1, `rating summary not backfilled: ${JSON.stringify(venue.body.data.ratingSummary)}`);

const reviews = await req("GET", `/venues/${state.venueId}/reviews?page=1&pageSize=10`, undefined, token);
assert(reviews.status === 200 && reviews.body.data.items.some((r) => r.content.includes("场地整洁")), "review visible in public PUBLISHED list");

const dup = await req("POST", "/reviews", { reservationId: String(state.reservationId), rating: 4, content: "重复评价" }, token);
assert(dup.status === 409 && dup.body.code === "REVIEW_ALREADY_EXISTS", `duplicate review must be 409 REVIEW_ALREADY_EXISTS, got ${dup.status} ${JSON.stringify(dup.body)}`);

console.log("REVIEW LOOP SMOKE PASSED ✅ ratingSummary =", JSON.stringify(venue.body.data.ratingSummary));
