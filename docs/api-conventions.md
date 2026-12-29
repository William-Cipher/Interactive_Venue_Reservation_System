# API 与前后端通信规范

完整 60 个端点的路径、请求体和响应 Schema 以仓库 OpenAPI 契约为准：

- 契约源文件：`contracts/openapi/{openapi,shared,core-user,core-admin,ext}.yaml`
- 打包产物：`contracts/dist/openapi.yaml`
- 运行期 JSON（应用启动后）：`GET /api/v1/api-docs`（公开只读，用于 CI 契约对比）
- 专题图：`diagrams/02-interface-matrix-and-wire-spec.svg`、`04-user-rest-apis.svg`、`05-admin-rest-apis.svg`

## 1. Base URL、认证与安全

- 外部统一前缀：`/api/v1`（OpenAPI 中 `servers[0].url = "/api/v1"`，因此 `paths` 下写的是 `/auth/login` 等相对路径）。
- 请求头：`Authorization: Bearer <accessToken>`。
- 登录返回 `{ accessToken, tokenType: "Bearer", expiresIn: 86400, user: CurrentUser }`，前端 token 仅持久化到 `localStorage['civrs.token']`。
- **公开白名单接口**（无需 JWT）：
  - `POST /api/v1/auth/register`
  - `POST /api/v1/auth/login`
  - `GET /api/v1/files/{id}/content`（场地图片二进制；公开读是因为浏览器 `<img>` 标签不会带 Bearer 头）
  - `GET /api/v1/venues`、`GET /api/v1/venues/{id}`、`GET /api/v1/venues/{id}/slots`
  - `GET /api/v1/announcements`
  - `GET /api/v1/health`
  - `GET /api/v1/api-docs`（运行期接口契约 JSON）
- 其余接口必须携带有效 JWT 且数据库中账号 `status = ACTIVE`。账号被禁用后旧 token 下一次请求即被拒。

## 2. 响应信封与分页

成功（HTTP 200）：

```json
{
  "code": "OK",
  "message": "success",
  "data": { "id": "1024" },
  "traceId": "9ad37f6c2e184b5a"
}
```

失败（非 2xx HTTP 状态码，`data` 固定为 `null`）：

```json
{
  "code": "SLOT_FULL",
  "message": "所选时段剩余名额不足",
  "data": null,
  "traceId": "9ad37f6c2e184b5a"
}
```

参数校验失败（HTTP 400，`code = VALIDATION_FAILED`）额外返回顶层字段：

```json
"fieldErrors": [
  { "field": "purpose", "reason": "must not be blank" }
]
```

分页请求固定 `page`（从 1 开始，默认 1）与 `pageSize`（默认 10，最大 100）；返回 `data`：

```json
{
  "items": [],
  "page": 1,
  "pageSize": 10,
  "total": 0,
  "totalPages": 0
}
```

## 3. 数据类型、时间与版本

- **ID**：MySQL `BIGINT` 在 JSON 中一律序列化为**字符串**（如 `"1024"`），前端禁止 `Number(id)` 运算以免精度丢失；请求体中的 ID 也是字符串，由后端解析为正整数。
- **日期与时间**：
  - 日期：`YYYY-MM-DD`（如 `"2026-12-24"`）
  - 时段：`HH:mm:ss`（如 `"08:00:00"`）
  - 时间点（ISO 8601 带时区偏移）：如 `"2026-12-23T13:47:30+08:00"`，时区固定 `Asia/Shanghai`。公告写入 `startAt/endAt` 必须带偏移（如 `+08:00` 或 `Z`）。
- **乐观锁 `version`**：可修改资源均返回整数 `version`；更新状态、审核、取消、签到和 PUT/PATCH 修改需回传 `version`。冲突返回 `409 VERSION_CONFLICT`，前端重新拉取详情并提示用户复核，**不得自动重放写操作**。
- **`allowedActions`**：预约详情中服务端计算的可执行动作数组，元素为 `CANCEL`、`VIEW_CHECKIN`、`CREATE_REVIEW`（仅预约本人且满足条件时返回）。前端据此显示操作按钮，写接口仍二次鉴权。

## 4. 角色、身份与核心枚举

- `roles`（RBAC）：`USER`、`VENUE_ADMIN`、`SYSTEM_ADMIN`。学生与教师默认同属 `USER`（均具预约权限），`campusIdentity`（`STUDENT`/`TEACHER`）只是档案属性。
- 账号状态：`ACTIVE`、`DISABLED`。
- 场地状态：`OPEN`（开放可预约）、`MAINTENANCE`（维护中，用户端可见但不可预约）、`CLOSED`（关闭）。
- 用户端时段展示状态：
  - `AVAILABLE`：场地与时段均开放、当前时间早于开始时间、在 `maxAdvanceDays` 范围内且 `remaining > 0`
  - `FULL`：可开放且未截止但 `remaining = 0`
  - `CLOSED`：场地非 `OPEN` 或时段为 `CLOSED`
  - `BOOKING_CLOSED`：时段已开始（`now >= startAt`）或日期超过 `maxAdvanceDays`
- 预约状态：`PENDING`、`APPROVED`、`REJECTED`、`CANCELLED`、`CHECKED_IN`、`COMPLETED`、`EXPIRED`。
- 评价状态：`PUBLISHED`、`HIDDEN`。公告状态：`DRAFT`、`PUBLISHED`、`OFFLINE`（用户端只显示 `PUBLISHED` 且当前在 `startAt~endAt` 内）。
- 个人通知 `type`（仅 5 种）：
  - `RESERVATION_APPROVED`
  - `RESERVATION_REJECTED`
  - `RESERVATION_CANCELLED`（管理员取消或他人操作取消时发送）
  - `RESERVATION_EXPIRED`
  - `CHECKIN_SUCCESS`

## 5. 核心业务规则参数与错误码

默认场地规则（可在场地 `rules` 中配置）：

- `maxAdvanceDays = 14`：从服务端当天日期起最多提前 14 天（含当天）。
- 演示场地的 `cancelBeforeMinutes = 120`。待审核可随时取消。已通过须满足 `now <= startAt - cancelBeforeMinutes`。
- `maxPeoplePerBooking = min(50, venue.capacity)`：`peopleCount` 还须 ≤ `min(remaining, venue.capacity, maxPeoplePerBooking)`。
- **预订截止时间**：`startAt`（时段开始后不能再新建预约），场地还须 `OPEN`、时段还须 `OPEN`。
- 只有已通过的预约可在开始前 15 分钟至开始后 30 分钟（含两端，最迟为时段结束）自助签到或由管理员核销。
- 新建时段 `windows[].exclusive` 默认 true，单个团体可预约整个时段。传 false 时按人数共享。详见 [MySQL 与接口联调](backend-mysql.md)。

### 错误码速查

| HTTP | `code` | 说明与前端动作 |
|---|---|---|
| 400 | `VALIDATION_FAILED`、`BAD_REQUEST` | 参数格式/约束错误；有 `fieldErrors` 显示在对应表单项 |
| 401 | `UNAUTHORIZED` | 未登录/token 过期；非登录接口清 token 跳登录（带安全 redirect） |
| 401 | `BAD_CREDENTIALS` | 登录账号或密码错误；在登录表单原地提示，不清其他页面路由 |
| 403 | `FORBIDDEN`、`VENUE_SCOPE_FORBIDDEN` | 角色不足或非负责场地；保留登录态提示 |
| 403 | `ACCOUNT_DISABLED` | 账号被禁用；提示联系管理员并退出当前会话 |
| 404 | `RESOURCE_NOT_FOUND` | 资源不存在或普通用户访问他人预约/签到卡（防枚举） |
| 409 | `ACCOUNT_ALREADY_EXISTS`、`CAMPUS_ID_ALREADY_EXISTS` | 账号/学工号重复 |
| 409 | `SLOT_FULL` | 时段余量不足；用户端保留表单内容并刷新时段列表 |
| 409 | `SLOT_UNAVAILABLE` | 时段/场地关闭或不可预约；刷新场地和时段 |
| 409 | `BOOKING_WINDOW_CLOSED` | 超出可预订日期窗口或时段已开始 |
| 409 | `DUPLICATE_ACTIVE_RESERVATION` | 本人在该时段已有 `PENDING/APPROVED` 单；引导去“我的预约”查看 |
| 409 | `SLOT_TIME_INVALID` | `slotId` 不属于该 `venueId` 或日期与时段不一致 |
| 409 | `IDEMPOTENCY_KEY_REUSED` | 同一 `Idempotency-Key` 对应了不同请求参数 |
| 409 | `RESERVATION_STATE_INVALID` | 当前状态不允许取消/审核/签到等流转 |
| 409 | `VERSION_CONFLICT` | 乐观锁版本过期；刷新详情让用户复核 |
| 409 | `SLOT_OVERLAP` / `SLOT_CAPACITY_TOO_SMALL` / `VENUE_SLOT_CONFLICT` | 时段重叠 / 新容量小于已占人数 |
| 409 | `SLOT_HAS_ACTIVE_RESERVATIONS` / `VENUE_HAS_ACTIVE_RESERVATIONS` | 存在未来有效预约，禁止直接关闭时段/场地（需先取消或驳回） |
| 409 | `SLOT_ALREADY_STARTED` | 已开始时段不允许创建或修改 |
| 409 | `CHECKIN_WINDOW_INVALID` / `CHECKIN_DUPLICATE` | 不在签到窗口 / 已有签到记录 |
| 409 | `REVIEW_NOT_ALLOWED` / `REVIEW_ALREADY_EXISTS` | 非完成态不可评 / 重复评价 |
| 409 | `LAST_SYSTEM_ADMIN` | 操作会移除最后一名启用系统管理员，已拒绝 |
| 413 | `FILE_TOO_LARGE` | 图片超过 5MB（Nginx `client_max_body_size 10m` 确保返回 JSON 而非网关 HTML） |
| 429 | `LOGIN_RATE_LIMITED` | 同 IP+账号 10 分钟内失败 5 次；响应头含 `Retry-After: 600` |
| 500 | `INTERNAL_ERROR` | 通用文案“系统繁忙，请稍后重试”，不返回堆栈；凭 `traceId` 查日志 |

## 6. 幂等键生命周期（前端必须照做）

1. 打开预约确认弹窗时生成 `crypto.randomUUID()` 作为 `draftKey`。
2. 点击提交时把 `draftKey` 放入请求头 `Idempotency-Key`（不要在每次点击时生成新 UUID），并将按钮设为 `loading` 禁用。
3. **网络超时、断网、无响应或网关 502/504 重试必须继续使用原 `draftKey`**：
   - 若第一次请求其实已建单成功，后端命中唯一键并比对 `request_hash` 相同，会直接返回原预约（200）。
4. 仅当用户修改了核心字段（`venueId`、`slotId`、`bookingDate`、`peopleCount`）或点击“重新填写”时，重新生成新的 UUID。
5. 普通参数校验失败（请求未落库，不占用幂等唯一键）修改表单后沿用原键重试即可；若收到 `IDEMPOTENCY_KEY_REUSED`（说明该键已绑定其他已落库请求体），前端会自动生成新的 UUID 并刷新时段列表供用户再次确认。

## 6. 场馆共享与临时拼场接口（B 提供，登录用户可用）

- `GET /venues/{id}/pairings?bookingDate=YYYY-MM-DD&slotId=...`：查看场地某日拼场列表（仅展示原预约仍有效且未开始的记录；含 `myStatus` 标识当前用户关系 `ORGANIZER/JOINED/NONE`）。
- `POST /reservations`（扩展）：请求体可选 `pairing: { currentPeople, neededPeople, skillLevel, description }`，与预约同事务创建；`skillLevel` 为 `ANY/BEGINNER/INTERMEDIATE/ADVANCED`。
- `POST /pairings`：为本人已有的 `PENDING/APPROVED` 且未开始预约单独发布拼场（非本人预约返回 404）。
- `POST /pairings/{id}/join`：体 `{ peopleCount }`；行锁串行化加入操作，超剩余名额拒绝。
- `POST /pairings/{id}/quit`：退出本人已加入的拼场并回补剩余招募名额（若已结束招募则保持 `CLOSED`）。
- `POST /pairings/{id}/close`：仅发起人可结束招募（非发起人 403）。
- `GET /pairings/my`：返回我发起或当前已加入的拼场列表。

**时段响应扩展**：`SlotAvailability` 新增非必填字段 `openPairingCount`（该时段当前 `OPEN` 状态的拼场帖子数），用于时段卡角标提示。

**专属错误码**：`409 PAIRING_NUMBERS_INVALID`（人数小于 1、超过单次招募上限或与场地容量不符）、`409 PAIRING_ALREADY_EXISTS`（该预约已有拼场帖）、`409 PAIRING_SELF_JOIN`（发起人加入自己的局）、`409 PAIRING_ALREADY_JOINED`（重复加入）、`409 PAIRING_FULL`（剩余招募名额不足）、`409 PAIRING_NOT_OPEN`（已结束/已取消/原预约失效或已开始）、`409 PAIRING_NOT_JOINED`（未加入却执行退出）；字段格式错误走统一 `400 VALIDATION_FAILED`。
