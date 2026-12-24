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
code(await req("POST", "/reservations"), 401, "UNAUTHORIZED", "anonymous booking");
ok(await req("GET", "/venues"), "anonymous venue list");
ok(await req("GET", "/announcements"), "anonymous announcements");
assert(stuLogin.user.roles.includes("USER"), "student has USER role");

const regBody = { account: `smoke_${suffix}`.slice(0, 28), password: "SmokePass123", name: "冒烟用户", campusId: `C${suffix}`.slice(0, 20), campusIdentity: "STUDENT" };
const regUser = ok(await req("POST", "/auth/register", { body: regBody }), "register new user");
assert(regUser.user.roles.length === 1 && regUser.user.roles[0] === "USER", "registration cannot self-assign admin roles");
const regToken = regUser.accessToken;
code(await req("POST", "/auth/register", { body: regBody }), 409, "ACCOUNT_ALREADY_EXISTS", "duplicate account registration");
code(await req("GET", "/admin/users", { token: regToken }), 403, "FORBIDDEN", "ordinary user blocked from admin users");

// Venue scope protection
const scopeVenue = ok(await req("POST", "/admin/venues", { token: adminToken, body: { name: `范围隔离场地-${suffix}`, type: "研讨室", location: "测试楼 101", capacity: 20, description: "scope test", openTime: "00:00:00", closeTime: "23:59:59", rules: { maxAdvanceDays: 14, cancelBeforeMinutes: 120, maxPeoplePerBooking: 20 } } }), "system admin creates venue");
code(await req("PATCH", `/admin/venues/${scopeVenue.id}/status`, { token: managerToken, body: { status: "MAINTENANCE", version: scopeVenue.version } }), 403, "VENUE_SCOPE_FORBIDDEN", "venue manager cannot manage unassigned venue");

// Unused slots and venues can be removed without affecting history.
const adminVenue = body => req("POST", "/admin/venues", {token:adminToken, body});
const temp = ok(await adminVenue({ ...scopeVenue, name: `删除测试-${suffix}` }), "create temporary venue");
const day = dateStr(4);
const tmpWindow = { startTime:"08:00:00", endTime:"09:00:00", capacity:5 };
const tmpBatch = windows => req("POST", "/admin/slots/batch", {token:adminToken, body:{
  venueId:temp.id, startDate:day, endDate:day, daysOfWeek:[1,2,3,4,5,6,7], windows }});
const parallel = await Promise.all([tmpBatch([tmpWindow]), tmpBatch([{...tmpWindow, endTime:"09:30:00"}])]);
assert(parallel.filter(r => r.status === 200).length === 1 && parallel.some(r => r.body.code === "SLOT_OVERLAP"), "parallel overlap rejected");
const tmpSlot = ok(await req("GET", `/venues/${temp.id}/slots?date=${day}`), "temporary slot").items[0];
code(await req("DELETE", `/admin/slots/${tmpSlot.slotId}?version=2`, {token:adminToken}), 409, "VERSION_CONFLICT", "delete old version");
ok(await req("DELETE", `/admin/slots/${tmpSlot.slotId}?version=0`, {token:adminToken}), "delete unused slot");
ok(await req("DELETE", `/admin/venues/${temp.id}?version=0`, {token:adminToken}), "delete unused venue");
code(await req("GET", `/venues/${temp.id}`), 404, "RESOURCE_NOT_FOUND", "deleted venue unavailable");
const announcement = ok(await req("POST", "/admin/announcements", {token:adminToken, body:{
  title:`测试公告-${suffix}`, content:"请遵守预约时间", status:"PUBLISHED",
  startAt:new Date(Date.now()-60_000).toISOString(), endAt:new Date(Date.now()+60_000).toISOString() }}), "publish announcement");
const publicNews = async () => ok(await req("GET", "/announcements"), "public announcements").items;
assert((await publicNews()).some(n => n.id === announcement.id), "published notice visible");
ok(await req("PUT", `/admin/announcements/${announcement.id}`, {token:adminToken, body:{...announcement,status:"OFFLINE"}}), "offline notice");
assert(!(await publicNews()).some(n => n.id === announcement.id), "offline notice invisible");

// Concurrency oversell protection on a dedicated slot of capacity 3
const tomorrow = dateStr(1);
const dow = new Date(tomorrow + "T12:00:00Z").getUTCDay() || 7;
ok(await req("POST", "/admin/slots/batch", { token: adminToken, body: { venueId: scopeVenue.id, startDate: tomorrow, endDate: tomorrow, daysOfWeek: [dow], windows: [{ startTime: "10:00:00", endTime: "12:00:00", capacity: 3, exclusive: false }] } }), "create capacity-3 slot");
const adminSlots = ok(await req("GET", `/admin/venues/${scopeVenue.id}/slots?startDate=${tomorrow}&endDate=${tomorrow}`, { token: adminToken }), "query admin slots");
const cSlot = adminSlots.find((s) => s.startTime === "10:00:00" && s.capacity === 3);
assert(cSlot, "capacity-3 slot exists");

const racers = [];
const contenderCount = Number(process.env.SMOKE_USERS || "6");
assert(Number.isInteger(contenderCount) && contenderCount >= 6 && contenderCount <= 50, "SMOKE_USERS must be 6..50");
for (let i = 0; i < contenderCount; i++) {
  const b = { account: `race_${suffix}_${i}`.slice(0, 28), password: "SmokePass123", name: `并发${i}`, campusId: `R${suffix}${i}`.slice(0, 20), campusIdentity: "STUDENT" };
  racers.push(ok(await req("POST", "/auth/register", { body: b }), `register racer ${i}`).accessToken);
}
const raceResults = await Promise.all(racers.map((token, i) => req("POST", "/reservations", {
  token, body: { venueId: scopeVenue.id, slotId: cSlot.id, bookingDate: tomorrow, purpose: `并发测试${i}`, peopleCount: 1 }, headers: { "Idempotency-Key": crypto.randomUUID() }
})));
const winners = raceResults.filter((r) => r.status === 200);
const losers = raceResults.filter((r) => r.status === 409);
assert(winners.length === 3, `expected exactly 3 winners, got ${winners.length}`);
assert(losers.length === racers.length - 3 && losers.every((r) => r.body.code === "SLOT_FULL"), "all losers get SLOT_FULL: " + JSON.stringify(losers.map((r) => ({ status: r.status, code: r.body?.code, message: r.body?.message }))));
console.log(`Shared mode PASS: ${racers.length} requests -> 3 winners, ${losers.length} SLOT_FULL`);

// Default exclusive mode lets a group reserve the entire room.
const batch = (windows) => req("POST", "/admin/slots/batch", { token: adminToken,
  body: { venueId: scopeVenue.id, startDate: tomorrow, endDate: tomorrow, daysOfWeek: [dow], windows } });
const exactWindow = { startTime: "14:00:00", endTime: "16:00:00", capacity: 20 };
ok(await batch([exactWindow]), "create exclusive slot");
code(await batch([{ ...exactWindow, startTime: "13:00:00" }]), 409, "SLOT_OVERLAP", "reject overlap");
code(await batch([{ ...exactWindow, capacity: 21 }]), 400, "VALIDATION_FAILED", "capacity bound");
const loadWindow = async () => ok(await req("GET", `/venues/${scopeVenue.id}/slots?date=${tomorrow}`), "public slots")
  .items.find(s => s.startTime === exactWindow.startTime);
const exclusive = await loadWindow();
assert(exclusive.exclusive && exclusive.remaining === 20, "default mode is exclusive");
const booking = { venueId: scopeVenue.id, slotId: exclusive.slotId, bookingDate: tomorrow, purpose: "整场预约", peopleCount: 2 };
const book = (token, key = crypto.randomUUID()) => req("POST", "/reservations", {
  token, body: booking, headers: { "Idempotency-Key": key }
});
code(await req("POST", "/reservations", { token: regToken, body: booking }), 400, "BAD_REQUEST", "missing idempotency key");
code(await book(adminToken), 403, "FORBIDDEN", "admin account cannot book");
const concurrentKey = crypto.randomUUID();
const retries = await Promise.all(Array.from({ length: 10 }, () => book(regToken, concurrentKey)));
const idSet = new Set(retries.map(r => ok(r, "concurrent idempotent retry").id));
assert(idSet.size === 1, "all retries replay one booking");
const reserved = retries[0].body.data;
assert(reserved.allowedActions.includes("CANCEL"), "owner has cancel action on create");
code(await book(regToken), 409, "DUPLICATE_ACTIVE_RESERVATION", "duplicate with a new key");
code(await book(stuToken), 409, "SLOT_FULL", "exclusive means one order");
assert((await loadWindow()).remaining === 0, "exclusive slot unavailable even for a small group");
for (const action of ["reject", "cancel", "approve"]) {
  code(await req("POST", `/admin/reservations/${reserved.id}/${action}`, {
    token: adminToken, body: { version: reserved.version + 1, reason: "旧页面" }
  }), 409, "VERSION_CONFLICT", "wrong version " + action);
}
code(await req("PUT", `/admin/slots/${exclusive.slotId}`, { token: adminToken,
  body: { ...exactWindow, version: 1, startTime: "14:30:00" } }), 409, "SLOT_HAS_ACTIVE_RESERVATIONS", "cannot move occupied slot");
code(await req("PATCH", `/admin/venues/${scopeVenue.id}/status`, {token: adminToken,
  body: {status:"MAINTENANCE", version:0}}), 409, "VENUE_HAS_ACTIVE_RESERVATIONS", "cannot close occupied venue");
ok(await req("POST", `/reservations/${reserved.id}/cancel`, {token:regToken, body:{version: reserved.version}}), "cancel exclusive");
assert((await loadWindow()).remaining === 20, "exclusive capacity restored");
const result = await Promise.all(racers.map(token => book(token)));
assert(result.filter(r => r.status === 200).length === 1 &&
       result.filter(r => r.status === 409 && r.body.code === "SLOT_FULL").length === racers.length - 1, "one exclusive winner");
console.log("Exclusive mode PASS: 10 retries -> 1 order, " + racers.length + " users -> 1 winner");
const filtered = ok(await req("GET", `/admin/reservations?userId=${regUser.user.id}`, {token: adminToken}), "filter user");
assert(filtered.total === 1 && filtered.items[0].id === reserved.id, "admin sees selected user only");
const account = ok(await req("GET", `/admin/users?keyword=${regBody.account}`, { token: adminToken }), "find account").items[0];
const setStatus = (status, version) => req("PATCH", `/admin/users/${account.id}/status`, {token: adminToken, body:{status,version}});
const disabled = ok(await setStatus("DISABLED", account.version), "disable user");
code(await book(regToken), 401, "UNAUTHORIZED", "disabled account old token");
code(await req("POST", "/auth/login", {body: {account:regBody.account, password:regBody.password}}), 403, "ACCOUNT_DISABLED", "disabled login");
ok(await setStatus("ACTIVE", disabled.version), "restore user");
code(await req("DELETE", `/admin/venues/${scopeVenue.id}?version=0`, {token:adminToken}), 409, "VENUE_HAS_HISTORY", "protect history");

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
const secondUserToken = stuToken;
code(await req("GET", `/reservations/${first.id}`, { token: secondUserToken }), 404, "RESOURCE_NOT_FOUND", "non-owner reservation detail returns 404");

// Keep this window short so the real scheduler can finish the booking for smoke-review.
const start = new Date(Date.now() + 30_000);
if (shanghaiParts(start).date !== shanghaiParts(new Date(+start + 10_000)).date) {
  start.setTime(+start + 11_000);
}
const startP = shanghaiParts(start);
const endP = shanghaiParts(new Date(+start + 10_000));
let checkedInReservationId = null;
let checkVenueId = null;
if (startP.date === endP.date) {
  const inDow = new Date(startP.date + "T12:00:00Z").getUTCDay() || 7;
  ok(await req("POST", "/admin/slots/batch", { token: adminToken, body: { venueId: scopeVenue.id, startDate: startP.date, endDate: startP.date, daysOfWeek: [inDow], windows: [{ startTime: startP.time, endTime: endP.time, capacity: 5, exclusive: false }] } }), "create checkin slot");
  const cs = ok(await req("GET", `/admin/venues/${scopeVenue.id}/slots?startDate=${startP.date}&endDate=${startP.date}`, { token: adminToken }), "find checkin slot").find((s) => s.startTime === startP.time);
  assert(cs, "checkin slot created");
  const chkBody = { venueId: scopeVenue.id, slotId: cs.id, bookingDate: startP.date, purpose: "签到流程验证", peopleCount: 1 };
  const selfCreate = () => req("POST", "/reservations", { token: regToken, body: chkBody, headers: { "Idempotency-Key": crypto.randomUUID() } });
  const late = ok(await selfCreate(), "near-start pending");
  ok(await req("POST", `/reservations/${late.id}/cancel`, {token:regToken, body:{version:late.version}}), "pending cancel inside two hours");
  const selfOrder = ok(await selfCreate(), "self checkin order");
  const ready = ok(await req("POST", `/admin/reservations/${selfOrder.id}/approve`, {token:adminToken, body:{version:selfOrder.version}}), "approve self checkin");
  code(await req("POST", `/reservations/${ready.id}/cancel`, {token:regToken, body:{version:ready.version}}), 409, "RESERVATION_STATE_INVALID", "approved inside two hours");
  const self = token => req("POST", `/reservations/${ready.id}/checkin`, {token, body:{version:ready.version}});
  code(await self(stuToken), 404, "RESOURCE_NOT_FOUND", "another user cannot check in");
  assert(ok(await self(regToken), "self checkin").reservation.status === "CHECKED_IN", "self checkin succeeds");
  code(await self(regToken), 409, "CHECKIN_DUPLICATE", "self checkin once");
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
  writeFileSync(stateFile, JSON.stringify({ reservationId: checkedInReservationId, account: "student01", venueId: checkVenueId, date: startP.date }, null, 2));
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

assert(stats.popularSlots.length > 0 && stats.activeByVenue.some(s => s.venueId === scopeVenue.id && s.activeCount === 4), "scope venue has 4 active bookings");
code(await req("GET", `/admin/stats/overview?from=${statFrom}&to=${statTo}&venueId=${scopeVenue.id}`, {token: managerToken}), 403, "VENUE_SCOPE_FORBIDDEN", "stats scope");
console.log("ALL HTTP SMOKE CHECKS PASSED ✅");
if (checkedInReservationId) console.log(`Next review phase state saved to ${stateFile} (reservation ${checkedInReservationId})`);
