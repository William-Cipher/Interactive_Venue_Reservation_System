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

const login = await req("POST", "/auth/login", { account: state.account, password: state.password });
assert(login.status === 200 && login.body.code === "OK", "login for review phase");
const token = login.body.data.accessToken;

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
