#!/usr/bin/env node
// CIVRS 场馆共享与临时拼场专项接口冒烟脚本（连真实后端运行，验证后保留演示数据于专用测试场地）
const base = process.env.SMOKE_BASE_URL || "http://localhost:8080/api/v1";
const suffix = Date.now().toString(36);

function assert(cond, msg) { if (!cond) throw new Error("ASSERT FAILED: " + msg); }
async function req(method, path, { token, body, headers = {} } = {}) {
  const h = { ...headers };
  if (body !== undefined) h["Content-Type"] = "application/json";
  if (token) h.Authorization = `Bearer ${token}`;
  const res = await fetch(base + path, { method, headers: h, body: body === undefined ? undefined : JSON.stringify(body) });
  const ct = res.headers.get("content-type") || "";
  return { status: res.status, body: ct.includes("json") ? await res.json() : null };
}
function ok(r, label) { if (r.status < 200 || r.status >= 300 || r.body?.code !== "OK") throw new Error(`${label} failed: HTTP ${r.status} ${JSON.stringify(r.body)}`); return r.body.data; }
function code(r, status, codeStr, label) {
  assert(r.status === status, `${label}: expected HTTP ${status}, got ${r.status} ${JSON.stringify(r.body)}`);
  assert(r.body?.code === codeStr, `${label}: expected code ${codeStr}, got ${r.body?.code}`);
}
function dateStr(offsetDays) { const d = new Date(Date.now() + offsetDays * 86400000); return d.toLocaleDateString("en-CA", { timeZone: "Asia/Shanghai" }); }

console.log(`Running CIVRS pairing smoke test against ${base}`);

// 0. 未登录不可访问拼场接口
code(await req("GET", "/venues/1/pairings"), 401, "UNAUTHORIZED", "pairing list requires login");
code(await req("POST", "/pairings/1/join", { body: { peopleCount: 1 } }), 401, "UNAUTHORIZED", "join requires login");

// 1. 准备账号
const adminToken = ok(await req("POST", "/auth/login", { body: { account: "admin", password: "Admin@123456" } }), "admin login").accessToken;
const orgLogin = ok(await req("POST", "/auth/login", { body: { account: "student01", password: "User@123456" } }), "student01 login");
const orgToken = orgLogin.accessToken;
const joinerMainToken = ok(await req("POST", "/auth/login", { body: { account: "teacher01", password: "User@123456" } }), "teacher01 login").accessToken;

const racers = [];
for (let i = 0; i < 5; i++) {
  const body = { account: `pair_${suffix}_${i}`.slice(0, 28), password: "PairTest123", name: `球友${i}`, campusId: `P${suffix}${i}`.slice(0, 20), campusIdentity: "STUDENT" };
  racers.push(ok(await req("POST", "/auth/register", { body }), `register pair user ${i}`).accessToken);
}

// 2. 专用场地与三个时段（容量 20，明日，避免与种子时段重叠）
const venue = ok(await req("POST", "/admin/venues", {
  token: adminToken,
  body: {
    name: `拼场专项测试馆-${suffix}`, type: "羽毛球", location: "体育馆 3 楼", capacity: 20,
    description: "拼场功能接口冒烟专用", openTime: "00:00:00", closeTime: "23:59:59",
    rules: { maxAdvanceDays: 14, cancelBeforeMinutes: 30, maxPeoplePerBooking: 20 }
  }
}), "create pairing venue");
const tomorrow = dateStr(1);
const dow = new Date(tomorrow + "T12:00:00Z").getUTCDay() || 7;
ok(await req("POST", "/admin/slots/batch", {
  token: adminToken,
  body: { venueId: venue.id, startDate: tomorrow, endDate: tomorrow, daysOfWeek: [dow], windows: [
    { startTime: "10:00:00", endTime: "12:00:00", capacity: 20, exclusive: false },
    { startTime: "14:00:00", endTime: "16:00:00", capacity: 20, exclusive: false },
    { startTime: "18:00:00", endTime: "20:00:00", capacity: 20, exclusive: false }
  ] }
}), "create 3 slots");
const adminSlots = ok(await req("GET", `/admin/venues/${venue.id}/slots?startDate=${tomorrow}&endDate=${tomorrow}`, { token: adminToken }), "list slots");
const s1 = adminSlots.find((s) => s.startTime.startsWith("10:00"));
const s2 = adminSlots.find((s) => s.startTime.startsWith("14:00"));
assert(s1 && s2, "s1 and s2 slots exist");

// 3. 预约时同步填写拼场信息（场馆与时间自动取自预约）
const post1 = ok(await req("POST", "/reservations", {
  token: orgToken,
  headers: { "Idempotency-Key": crypto.randomUUID() },
  body: {
    venueId: venue.id, slotId: s1.id, bookingDate: tomorrow, purpose: "羽毛球双打约伴", peopleCount: 2,
    pairing: { currentPeople: 2, neededPeople: 2, skillLevel: "BEGINNER", description: "双打缺两位，自带球拍" }
  }
}), "create reservation with pairing");
assert(post1.status === "PENDING", "initial reservation is PENDING");

// 4. 其他用户选择场地后可看到拼场信息
const venueList = ok(await req("GET", `/venues/${venue.id}/pairings?bookingDate=${tomorrow}`, { token: joinerMainToken }), "joiner views venue pairings");
assert(venueList.length === 1, "one pairing visible on venue page");
const card = venueList[0];
assert(card.reservationId === post1.id && card.currentPeople === 2 && card.neededPeople === 2 && card.remainingPeople === 2, "pairing numbers correct");
assert(card.skillLevel === "BEGINNER" && card.description === "双打缺两位，自带球拍" && card.status === "OPEN" && card.myStatus === "NONE", "pairing detail fields correct");
assert(card.startTime.startsWith("10:00") && card.endTime.startsWith("12:00"), "pairing time derived from slot");
const filteredEmpty = ok(await req("GET", `/venues/${venue.id}/pairings?bookingDate=${tomorrow}&slotId=${s2.id}`, { token: joinerMainToken }), "filter by slotId");
assert(filteredEmpty.length === 0, "slotId filter works");
const daySlots = ok(await req("GET", `/venues/${venue.id}/slots?date=${tomorrow}`, { token: joinerMainToken }), "slots with pairing badge");
assert(daySlots.items.find((s) => s.slotId === s1.id).openPairingCount === 1, "slot s1 openPairingCount=1");
assert(daySlots.items.find((s) => s.slotId === s2.id).openPairingCount === 0, "slot s2 openPairingCount=0");
console.log("PASS: booking+pairing atomic creation, venue visibility & slot badge");

// 5. 规则负向：发起人不能加自己的局、非发起人不能结束招募、重复发单与越权防探测
const pid = card.id;
code(await req("POST", `/pairings/${pid}/join`, { token: orgToken, body: { peopleCount: 1 } }), 409, "PAIRING_SELF_JOIN", "organizer self join blocked");
code(await req("POST", `/pairings/${pid}/close`, { token: joinerMainToken }), 403, "FORBIDDEN", "non-organizer close blocked");
code(await req("POST", "/pairings", { token: orgToken, body: { reservationId: post1.id, currentPeople: 2, neededPeople: 1 } }), 409, "PAIRING_ALREADY_EXISTS", "duplicate post for reservation blocked");
code(await req("POST", "/pairings", { token: joinerMainToken, body: { reservationId: post1.id, currentPeople: 1, neededPeople: 1 } }), 404, "RESOURCE_NOT_FOUND", "cannot create pairing on others reservation");

// 6. 加入、防重复加入、满员自动置 FULL 与并发不超招
const afterJoin1 = ok(await req("POST", `/pairings/${pid}/join`, { token: joinerMainToken, body: { peopleCount: 1 } }), "teacher01 joins 1 person");
assert(afterJoin1.joinedPeople === 1 && afterJoin1.remainingPeople === 1 && afterJoin1.status === "OPEN" && afterJoin1.myStatus === "JOINED", "after first join state");
code(await req("POST", `/pairings/${pid}/join`, { token: joinerMainToken, body: { peopleCount: 1 } }), 409, "PAIRING_ALREADY_JOINED", "duplicate join blocked");

// 最后 1 个名额由 4 个不同用户同时抢 -> 恰好 1 人成功，3 人收到 PAIRING_FULL
const raceResults = await Promise.all(racers.slice(0, 4).map((tk) => req("POST", `/pairings/${pid}/join`, { token: tk, body: { peopleCount: 1 } })));
const winners = raceResults.filter((r) => r.status === 200 && r.body?.code === "OK");
const losers = raceResults.filter((r) => r.status === 409 && r.body?.code === "PAIRING_FULL");
assert(winners.length === 1 && losers.length === 3, `join race expected 1 winner and 3 PAIRING_FULL, got ${winners.length}/${losers.length}: ${JSON.stringify(raceResults.map((r) => r.body?.code))}`);
assert(winners[0].body.data.status === "FULL" && winners[0].body.data.remainingPeople === 0, "post automatically becomes FULL when full");
code(await req("POST", `/pairings/${pid}/join`, { token: racers[4], body: { peopleCount: 1 } }), 409, "PAIRING_FULL", "joining FULL post rejected");
console.log("PASS: join atomicity, 4-way concurrency race (1 win / 3 PAIRING_FULL), auto-FULL");

// 7. 退出拼场释放名额并自动恢复 OPEN；发起人结束招募后状态保持 CLOSED
let winnerIdx = raceResults.findIndex((r) => r.status === 200);
const actualWinnerToken = racers[winnerIdx];
const afterQuit = ok(await req("POST", `/pairings/${pid}/quit`, { token: actualWinnerToken }), "winner quits");
assert(afterQuit.status === "OPEN" && afterQuit.joinedPeople === 1 && afterQuit.remainingPeople === 1 && afterQuit.myStatus === "NONE", "quit restores OPEN and remaining count");
code(await req("POST", `/pairings/${pid}/quit`, { token: actualWinnerToken }), 409, "PAIRING_NOT_JOINED", "double quit rejected");
const closedPost = ok(await req("POST", `/pairings/${pid}/close`, { token: orgToken }), "organizer closes post");
assert(closedPost.status === "CLOSED", "closed status");
code(await req("POST", `/pairings/${pid}/join`, { token: racers[4], body: { peopleCount: 1 } }), 409, "PAIRING_NOT_OPEN", "cannot join CLOSED post");

// 8. 预约带拼场参数非法时整单事务回滚（不占名额、不建预约单）
const beforeSlots = ok(await req("GET", `/venues/${venue.id}/slots?date=${tomorrow}`, { token: orgToken }), "slots before invalid pairing");
const remainBefore = beforeSlots.items.find((s) => s.slotId === s2.id).remaining;
code(await req("POST", "/reservations", {
  token: orgToken,
  headers: { "Idempotency-Key": crypto.randomUUID() },
  body: { venueId: venue.id, slotId: s2.id, bookingDate: tomorrow, purpose: "参数超限测试", peopleCount: 2, pairing: { currentPeople: 15, neededPeople: 10, skillLevel: "ANY" } }
}), 409, "PAIRING_NUMBERS_INVALID", "pairing sum exceeding capacity rejected");
const afterInvalidSlots = ok(await req("GET", `/venues/${venue.id}/slots?date=${tomorrow}`, { token: orgToken }), "slots after invalid pairing");
assert(afterInvalidSlots.items.find((s) => s.slotId === s2.id).remaining === remainBefore, "slot reserved_count rolled back on invalid pairing");
const myAfterRollback = ok(await req("GET", "/reservations/my?status=PENDING&page=1&pageSize=100", { token: orgToken }), "my reservations after rollback");
assert(!myAfterRollback.items.some((r) => r.slotId === s2.id), "no reservation row persisted after pairing validation failure");
code(await req("POST", "/reservations", {
  token: orgToken,
  headers: { "Idempotency-Key": crypto.randomUUID() },
  body: { venueId: venue.id, slotId: s2.id, bookingDate: tomorrow, purpose: "零人数测试", peopleCount: 2, pairing: { currentPeople: 0, neededPeople: 1, skillLevel: "ANY" } }
}), 400, "VALIDATION_FAILED", "zero currentPeople rejected with 400");
console.log("PASS: invalid pairing rolls back entire reservation transaction (no quota leak)");

// 9. 已有预约单独发布拼场 + 取消预约联动作废拼场
const r2 = ok(await req("POST", "/reservations", {
  token: orgToken,
  headers: { "Idempotency-Key": crypto.randomUUID() },
  body: { venueId: venue.id, slotId: s2.id, bookingDate: tomorrow, purpose: "订场后补发拼场", peopleCount: 2 }
}), "create plain reservation on s2");
const post2 = ok(await req("POST", "/pairings", {
  token: orgToken,
  body: { reservationId: r2.id, currentPeople: 2, neededPeople: 3, skillLevel: "INTERMEDIATE", description: "补发拼场，水平中等即可" }
}), "standalone create pairing");
assert(post2.status === "OPEN" && post2.remainingPeople === 3, "standalone pairing created");

const orgMine = ok(await req("GET", "/pairings/my", { token: orgToken }), "organizer my pairings");
assert(orgMine.some((p) => p.id === post2.id && p.myStatus === "ORGANIZER"), "myList includes ORGANIZER role");

ok(await req("POST", `/reservations/${r2.id}/cancel`, { token: orgToken, body: { version: r2.version, reason: "不去了" } }), "cancel underlying reservation");
const afterCancelVenueList = ok(await req("GET", `/venues/${venue.id}/pairings?bookingDate=${tomorrow}`, { token: joinerMainToken }), "venue pairings after cancel");
assert(!afterCancelVenueList.some((p) => p.id === post2.id), "cancelled reservation pairing immediately hidden from venue board");
const myAfterCancel = ok(await req("GET", "/pairings/my", { token: orgToken }), "organizer my pairings after cancel");
assert(myAfterCancel.find((p) => p.id === post2.id)?.status === "CANCELLED", "event listener marked pairing CANCELLED in DB");
code(await req("POST", `/pairings/${post2.id}/join`, { token: racers[4], body: { peopleCount: 1 } }), 409, "PAIRING_NOT_OPEN", "joining pairing of cancelled reservation rejected");

// 我参加的列表包含仍有效的 teacher01 加入记录
const joinerMine = ok(await req("GET", "/pairings/my", { token: joinerMainToken }), "joiner my pairings");
assert(joinerMine.some((p) => p.id === pid && p.myStatus === "JOINED"), "joiner myList includes JOINED post");
console.log("ALL PAIRING SMOKE CHECKS PASSED ✅", { venueId: venue.id, openPairingPostId: pid });
