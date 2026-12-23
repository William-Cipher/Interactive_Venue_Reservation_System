#!/usr/bin/env node
import { writeFileSync } from "node:fs";

const base = process.env.SMOKE_BASE_URL || "http://localhost:8080/api/v1";
const stateFile = process.env.SMOKE_STATE_FILE || "smoke-state.json";
const suffix = Date.now().toString(36);

function assert(cond, msg) { if (!cond) throw new Error("ASSERT FAILED: " + msg); }

async function req(method, path, { token, body, headers = {} } = {}) {
  const h = { ...headers };
  if (body !== undefined && !(body instanceof FormData)) h["Content-Type"] = "application/json";
  if (token) h.Authorization = `Bearer ${token}`;
  const res = await fetch(base + path, { method, headers: h, body: body === undefined ? undefined : body instanceof FormData ? body : JSON.stringify(body) });
  const ct = res.headers.get("content-type") || "";
  const parsed = ct.includes("json") ? await res.json() : await res.arrayBuffer();
  return { status: res.status, body: parsed };
}

function ok(r, label) { if (r.status < 200 || r.status >= 300 || r.body?.code !== "OK") throw new Error(`${label} failed: HTTP ${r.status} ${JSON.stringify(r.body)}`); return r.body.data; }
function code(r, status, codeStr, label) { assert(r.status === status, `${label}: expected HTTP ${status}, got ${r.status} ${JSON.stringify(r.body)}`); assert(r.body?.code === codeStr, `${label}: expected code ${codeStr}, got ${r.body?.code}`); }

function dateStr(offsetDays) { const d = new Date(Date.now() + offsetDays * 86400000); return d.toLocaleDateString("en-CA", { timeZone: "Asia/Shanghai" }); }
function shanghaiParts(date) {
  const parts = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai", year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23" }).formatToParts(date);
  const get = (t) => parts.find((p) => p.type === t).value;
  return { date: `${get("year")}-${get("month")}-${get("day")}`, time: `${get("hour")}:${get("minute")}:${get("second")}` };
}
async function poll(fn, label, tries = 25) { for (let i = 0; i < tries; i++) { if (await fn()) return; await new Promise((r) => setTimeout(r, 120)); } throw new Error("Polling timeout: " + label); }

console.log(`Running CIVRS smoke test against ${base}`);
const health = ok(await req("GET", "/health"), "health");
assert(health.status === "UP", "health status UP");

// Auth & RBAC
code(await req("GET", "/auth/me"), 401, "UNAUTHORIZED", "protected endpoint without token");
code(await req("POST", "/auth/login", { body: { account: "student01", password: "WrongPass123" } }), 401, "BAD_CREDENTIALS", "wrong password");
const adminToken = ok(await req("POST", "/auth/login", { body: { account: "admin", password: "Admin@123456" } }), "admin login").accessToken;
const managerToken = ok(await req("POST", "/auth/login", { body: { account: "venueadmin", password: "Admin@123456" } }), "venue admin login").accessToken;
const stuLogin = ok(await req("POST", "/auth/login", { body: { account: "student01", password: "User@123456" } }), "student login");
const stuToken = stuLogin.accessToken;
assert(stuLogin.user.roles.includes("USER"), "student has USER role");

const regBody = { account: `smoke_${suffix}`.slice(0, 28), password: "SmokePass123", name: "冒烟用户", campusId: `C${suffix}`.slice(0, 20), campusIdentity: "STUDENT" };
const regUser = ok(await req("POST", "/auth/register", { body: regBody }), "register new user");
assert(regUser.user.roles.length === 1 && regUser.user.roles[0] === "USER", "registration cannot self-assign admin roles");
const regToken = regUser.accessToken;
code(await req("POST", "/auth/register", { body: regBody }), 409, "ACCOUNT_ALREADY_EXISTS", "duplicate account registration");
code(await req("GET", "/admin/users", { token: regToken }), 403, "FORBIDDEN", "ordinary user blocked from admin users");

// Venue scope protection
const scopeVenue = ok(await req("POST", "/admin/venues", { token: adminToken, body: { name: `范围隔离场地-${suffix}`, type: "研讨室", location: "测试楼 101", capacity: 20, description: "scope test", openTime: "00:00:00", closeTime: "23:59:59", rules: { maxAdvanceDays: 14, cancelBeforeMinutes: 0, maxPeoplePerBooking: 20 } } }), "system admin creates venue");
code(await req("PATCH", `/admin/venues/${scopeVenue.id}/status`, { token: managerToken, body: { status: "MAINTENANCE", version: scopeVenue.version } }), 403, "VENUE_SCOPE_FORBIDDEN", "venue manager cannot manage unassigned venue");

// Concurrency oversell protection on a dedicated slot of capacity 3
const tomorrow = dateStr(1);
const dow = new Date(tomorrow + "T12:00:00Z").getUTCDay() || 7;
ok(await req("POST", "/admin/slots/batch", { token: adminToken, body: { venueId: scopeVenue.id, startDate: tomorrow, endDate: tomorrow, daysOfWeek: [dow], windows: [{ startTime: "10:00:00", endTime: "12:00:00", capacity: 3 }] } }), "create capacity-3 slot");
const adminSlots = ok(await req("GET", `/admin/venues/${scopeVenue.id}/slots?startDate=${tomorrow}&endDate=${tomorrow}`, { token: adminToken }), "query admin slots");
const cSlot = adminSlots.find((s) => s.startTime === "10:00:00" && s.capacity === 3);
assert(cSlot, "capacity-3 slot exists");

const racers = [];
for (let i = 0; i < 6; i++) {
  const b = { account: `race_${suffix}_${i}`.slice(0, 28), password: "SmokePass123", name: `并发${i}`, campusId: `R${suffix}${i}`.slice(0, 20), campusIdentity: "STUDENT" };
  racers.push(ok(await req("POST", "/auth/register", { body: b }), `register racer ${i}`).accessToken);
}
const raceResults = await Promise.all(racers.map((token, i) => req("POST", "/reservations", {
  token, body: { venueId: scopeVenue.id, slotId: cSlot.id, bookingDate: tomorrow, purpose: `并发测试${i}`, peopleCount: 1 }, headers: { "Idempotency-Key": crypto.randomUUID() }
})));
const winners = raceResults.filter((r) => r.status === 200);
const losers = raceResults.filter((r) => r.status === 409);
assert(winners.length === 3, `expected exactly 3 winners, got ${winners.length}`);
assert(losers.every((r) => r.body.code === "SLOT_FULL"), "all losers get SLOT_FULL: " + JSON.stringify(losers.map((r) => ({ status: r.status, code: r.body?.code, message: r.body?.message }))));
console.log("Concurrency test PASS: 6 requests -> 3 winners, 3 SLOT_FULL");

// Idempotency, approval notification, cancellation & rebooking
const venList = ok(await req("GET", "/venues?page=1&pageSize=50", { token: regToken }), "list venues");
const normalVenue = venList.items.find((v) => v.id !== scopeVenue.id && v.status === "OPEN");
assert(normalVenue, "seed venue available");
const targetDate = dateStr(2);
const daySlots = ok(await req("GET", `/venues/${normalVenue.id}/slots?date=${targetDate}`, { token: regToken }), "query slots for idempotency flow");
const slot = daySlots.items.find((s) => s.status === "AVAILABLE");
assert(slot, "available slot exists for flow test");
const idem = crypto.randomUUID();
const createBody = { venueId: normalVenue.id, slotId: slot.slotId, bookingDate: targetDate, purpose: "幂等联调测试", peopleCount: 1 };
const first = ok(await req("POST", "/reservations", { token: regToken, body: createBody, headers: { "Idempotency-Key": idem } }), "create reservation");
assert(first.status === "PENDING", "new reservation is PENDING");
const replay = ok(await req("POST", "/reservations", { token: regToken, body: createBody, headers: { "Idempotency-Key": idem } }), "idempotent replay");
assert(replay.id === first.id, "same idempotency key returns same reservation ID");
code(await req("POST", "/reservations", { token: regToken, body: { ...createBody, purpose: "不同参数" }, headers: { "Idempotency-Key": idem } }), 409, "IDEMPOTENCY_KEY_REUSED", "key reuse with different payload");

const approved = ok(await req("POST", `/admin/reservations/${first.id}/approve`, { token: adminToken, body: { version: first.version, comment: "smoke approve" } }), "admin approve");
assert(approved.status === "APPROVED", "approved status");
await poll(async () => {
  const n = await req("GET", "/notifications/my?type=RESERVATION_APPROVED&page=1&pageSize=10", { token: regToken });
  return n.status === 200 && n.body.data.items.some((x) => x.bizId === String(first.id));
}, "approval notification persisted");
const beforeUnread = ok(await req("GET", "/notifications/unread-count", { token: regToken }), "unread count").count;
assert(beforeUnread >= 1, "unread notification visible");
const myNotices = ok(await req("GET", "/notifications/my?page=1&pageSize=20", { token: regToken }), "notifications list");
const targetNotice = myNotices.items.find((n) => n.bizId === String(first.id));
await req("POST", `/notifications/${targetNotice.id}/read`, { token: regToken });
const afterUnread = ok(await req("GET", "/notifications/unread-count", { token: regToken }), "unread after read").count;
assert(afterUnread === beforeUnread - 1, "unread count decreases by exactly 1 after read");

// Cancellation frees slot active key; user can rebook and then be rejected (releasing again)
const cancelVenue = normalVenue;
const otherSlots = ok(await req("GET", `/venues/${cancelVenue.id}/slots?date=${dateStr(3)}`, { token: regToken }), "query cancellation slot").items.filter((s) => s.status === "AVAILABLE");
const cancelSlot = otherSlots.find((s) => s.slotId !== slot.slotId) || otherSlots[0];
const cBody = { venueId: cancelVenue.id, slotId: cancelSlot.slotId, bookingDate: dateStr(3), purpose: "取消重约验证", peopleCount: 1 };
const r1 = ok(await req("POST", "/reservations", { token: regToken, body: cBody, headers: { "Idempotency-Key": crypto.randomUUID() } }), "book before cancel");
const cancelled = ok(await req("POST", `/reservations/${r1.id}/cancel`, { token: regToken, body: { version: r1.version } }), "user cancel");
assert(cancelled.status === "CANCELLED", "cancelled state");
const r2 = ok(await req("POST", "/reservations", { token: regToken, body: cBody, headers: { "Idempotency-Key": crypto.randomUUID() } }), "rebook after cancel releases active_user_slot");
assert(r2.status === "PENDING" && r2.id !== r1.id, "rebooking creates a new active reservation");
const rejected = ok(await req("POST", `/admin/reservations/${r2.id}/reject`, { token: adminToken, body: { version: r2.version, reason: "时段调整" } }), "reject with reason");
assert(rejected.status === "REJECTED" && rejected.rejectReason === "时段调整", "rejected with reason");

// Privacy: non-owner sees 404
code(await req("GET", `/reservations/${r1.id}`, { token: regToken }), 200, "OK", "owner detail");
const secondUserToken = ok(await req("POST", "/auth/login", { body: { account: racers[0] ? "student01" : "none", password: "User@123456" } }), "login student01").accessToken;
code(await req("GET", `/reservations/${first.id}`, { token: secondUserToken }), 404, "RESOURCE_NOT_FOUND", "non-owner reservation detail returns 404");

// Check-in workflow on a dynamic slot starting 10 minutes from now (window is already open)
const now = new Date();
const startP = shanghaiParts(new Date(now.getTime() + 10 * 60000));
const endP = shanghaiParts(new Date(now.getTime() + 50 * 60000));
let checkedInReservationId = null;
let checkVenueId = null;
if (startP.date === endP.date) {
  const inDow = new Date(startP.date + "T12:00:00Z").getUTCDay() || 7;
  ok(await req("POST", "/admin/slots/batch", { token: adminToken, body: { venueId: scopeVenue.id, startDate: startP.date, endDate: startP.date, daysOfWeek: [inDow], windows: [{ startTime: startP.time, endTime: endP.time, capacity: 5 }] } }), "create checkin slot");
  const cs = ok(await req("GET", `/admin/venues/${scopeVenue.id}/slots?startDate=${startP.date}&endDate=${startP.date}`, { token: adminToken }), "find checkin slot").find((s) => s.startTime === startP.time);
  assert(cs, "checkin slot created");
  const chkBody = { venueId: scopeVenue.id, slotId: cs.id, bookingDate: startP.date, purpose: "签到流程验证", peopleCount: 1 };
  // Use student01 account to keep review smoke simple
  const booked = ok(await req("POST", "/reservations", { token: stuToken, body: chkBody, headers: { "Idempotency-Key": crypto.randomUUID() } }), "book checkin slot");
  const app = ok(await req("POST", `/admin/reservations/${booked.id}/approve`, { token: adminToken, body: { version: booked.version } }), "approve checkin booking");
  const ticket = ok(await req("GET", `/reservations/${booked.id}/checkin-ticket`, { token: stuToken }), "user checkin ticket");
  assert(ticket.checkinStatus === "READY" && ticket.qrPayload, "checkin QR ticket is READY");
  const preview = ok(await req("GET", `/admin/checkins/preview?reservationId=${booked.id}`, { token: adminToken }), "checkin preview");
  assert(preview.canConfirm, "preview canConfirm=true");
  const done = ok(await req("POST", "/admin/checkins", { token: adminToken, body: { reservationId: String(booked.id), version: preview.version } }), "confirm checkin");
  assert(done.reservation.status === "CHECKED_IN", "status moved to CHECKED_IN by A in B transaction");
  const dup = await req("POST", "/admin/checkins", { token: adminToken, body: { reservationId: String(booked.id), version: preview.version } });
  assert(dup.status === 409, "duplicate check-in rejected with 409");
  checkedInReservationId = done.reservation.id;
  checkVenueId = scopeVenue.id;
  writeFileSync(stateFile, JSON.stringify({ reservationId: checkedInReservationId, account: "student01", password: "User@123456", venueId: checkVenueId }, null, 2));
}

// Review must be rejected before COMPLETED
if (checkedInReservationId) {
  code(await req("POST", "/reviews", { token: stuToken, body: { reservationId: String(checkedInReservationId), rating: 5, content: "未完成不可评价" } }), 409, "REVIEW_NOT_ALLOWED", "review before COMPLETED rejected");
}

// Stats consistency
const statFrom = dateStr(-30), statTo = dateStr(7);
const stats = ok(await req("GET", `/admin/stats/overview?from=${statFrom}&to=${statTo}`, { token: adminToken }), "stats overview");
assert(stats.bookingTotal === Object.values(stats.statusCounts).reduce((a, b) => a + b, 0), "statusCounts sum equals bookingTotal");
assert(stats.dailyTrend.length === 38, "dailyTrend fills every calendar day");

console.log("ALL HTTP SMOKE CHECKS PASSED ✅");
if (checkedInReservationId) console.log(`Next review phase state saved to ${stateFile} (reservation ${checkedInReservationId})`);
