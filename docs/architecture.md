# CIVRS 总体架构与领域设计

## 1. 架构选型：模块化单体 + 单一 Vue SPA

MVP 团队只有 4 人、周期 6 周，不引入微服务注册中心、消息队列集群和跨服务分布式事务，而采用：

- **一个 Spring Boot 3 单体进程**：内部按 `core`（A）与 `ext`（B）划分包与表所有权，通过 Spring Bean 接口和进程内应用事件解耦。跨模块调用延迟低，本地事务可直接保证签到等跨模块操作的一致性。
- **一个 Vue 3 SPA（同一个 Nginx 构建产物）**：通过路由前缀 `/`（C 用户端）与 `/admin`（D 管理端）区分两大区域，`src/shared` 提供公共请求、登录态和通用组件。避免维护两套构建、两个登录页和跨域 Cookie。
- **数据库为唯一事实源**：MySQL 条件 UPDATE、唯一索引和事务保证预约不超卖、不重复；Redis 负责短期查询缓存、登录限流与定时任务互斥锁。

![运行架构与四人交付物](diagrams/00-master-blueprint.svg)

## 2. 代码分层与模块边界

后端包结构（单 Maven 模块，便于 4 人共享启动配置）：

```text
com.civrs
├── common/            # ApiResponse、PageResult、BizException、全局异常、TraceIdFilter、分页插件、工具类
├── security/          # JWT 签发与解析、JWT 过滤器、LoginUser、SecurityConfig、登录限流
├── modules/
│   ├── core/          # A：iam、venue、slot、reservation、seed；api（Facade 接口与快照 record）；event（领域事件）
│   └── ext/           # B：review、notification、announcement、checkin、stats、file、pairing；api（ReviewQueryFacade、PairingPostFacade、PairingQueryFacade）
└── CivrsApplication.java
```

### 为什么 `@MapperScan` 要指定 `annotationClass = Mapper.class`？

Facade 接口也是 Java `interface`。如果 MyBatis 扫描整个 `modules.*` 包而不限制注解，MyBatis 会为 `VenueAccessFacade` 等接口生成 Mapper 代理 Bean（Bean 名 `venueAccessFacade`），与实现类 `VenueService`（同样实现该接口）产生“同类型两个 Bean”冲突。因此所有真实 Mapper 显式标注 `@Mapper`，只注册这些接口。

### 循环依赖规避

`ReviewService`（B）需要调用 `ReservationQueryFacade`（A）验证评价资格；而 `ReservationService` 和 `VenueService`（A）组装响应时又需要调用 `ReviewQueryFacade`（B）。为避免 Spring 构造器循环依赖，A 通过构造器注入 **`ObjectProvider<ReviewQueryFacade>`**（延迟在查询执行时解析实例），形成单向初始化链。

## 3. 后端跨模块内部接口

定义位置：`core.api` 与 `ext.api`。所有 DTO 为纯 Java record，不依赖 Spring MVC 的 `ResponseEntity` 或 Servlet API；Java 内部 ID 用 `Long`，跨 HTTP 时才转成字符串。

### A 提供给 B（实现类：`ReservationService`、`VenueService`）

- `ReservationQueryFacade`
  - `Optional<ReservationSnapshot> findSnapshot(long reservationId)`
  - `List<ReservationSnapshot> findSnapshotsByIds(Collection<Long> ids)`（批量接口，避免管理端/评价列表逐条查询用户）
  - `ReservationSnapshot` 字段：`id, userId, venueId, venueName, venueLocation, slotId, bookingDate, startTime, endTime, peopleCount, status, version, purpose, applicantName, applicantCampusId, applicantAccount`。快照在查询时关联申请人档案，预约列表另在 `reservation` 中冗余 `venueName/venueLocation/startTime/endTime` 保证历史展示不受场地改名影响。
- `VenueAccessFacade`
  - `VenueScope scopeOf(long operatorId)`：`VenueScope(boolean all, Set<Long> venueIds)`，系统管理员 `all=true`。
  - `void assertCanManage(long operatorId, long venueId)`：非负责范围抛 `BizException(403, "VENUE_SCOPE_FORBIDDEN", ...)`。
- `ReservationCommandFacade`
  - `ReservationSnapshot markCheckedIn(long reservationId, long operatorId, long expectedVersion)`：注解 `@Transactional(propagation = Propagation.REQUIRED)`，必须加入调用方（B 签到服务）的事务。

### B 提供给 A（实现类：`ReviewService`）

- `ReviewQueryFacade`
  - `Map<Long, RatingSummary> summarizeByVenueIds(Collection<Long> venueIds)`：批量 ≤100，无评价场地也填充 `{avgRating:0.0, reviewCount:0}`，只统计 `PUBLISHED` 并按 1 位小数四舍五入。
  - `Set<Long> findReviewedReservationIds(Collection<Long> reservationIds)`：包含 `PUBLISHED` 和 `HIDDEN`（隐藏后也不允许同一预约重复评价）。

## 4. 数据库表与写权限

| 写 Owner | 表 | 关键约束 |
|---|---|---|
| A | `user_account`、`user_role` | `account` 唯一、`campus_id` 唯一；复合主键 `(user_id, role_code)`；角色包含 `USER/VENUE_ADMIN/SYSTEM_ADMIN` |
| A | `venue`、`venue_manager` | 状态 `OPEN/MAINTENANCE/CLOSED`，乐观锁 `version`；负责人复合主键 `(venue_id,user_id)` |
| A | `time_slot` | 具体日期行：唯一键 `(venue_id, booking_date, start_time, end_time)`；字段 `capacity, reserved_count, status, version` |
| A | `reservation` | 唯一键 `(user_id, idempotency_key)`；MySQL 生成列 `active_user_slot`（仅 `PENDING/APPROVED` 时非 NULL）唯一键；乐观锁 `version` |
| A | `approval_log` | 记录 `from_status → to_status`、`operator_id`、备注与时间 |
| B | `review` | `UNIQUE(reservation_id)` 一预约一评；`anonymous_flag`、`status(PUBLISHED/HIDDEN)`、`version` |
| B | `notification` | `UNIQUE(event_id, notification_type, recipient_id)` 事件消费幂等；`is_read`、`read_at` |
| B | `announcement` | 独立于个人通知，`start_at/end_at` 控制生效窗口，不物理删除（`OFFLINE` 下线） |
| B | `checkin_record` | `UNIQUE(reservation_id)` 防重复签到，与 A 的 `CHECKED_IN` 状态同事务提交 |
| B | `file_object` | `stored_name` 唯一（服务端 UUID 文件名）；`url` 入库后回写为 `/api/v1/files/{id}/content` |
| B | `pairing_post` | `UNIQUE(reservation_id)` 一预约一个招募；`current_people/needed_people/joined_people`；状态 `OPEN/FULL/CLOSED/CANCELLED`；行锁 `SELECT ... FOR UPDATE` + `version` 防超招 |
| B | `pairing_member` | `people_count`、`status(JOINED/QUIT)`；MySQL 生成列 `active_post_user` 仅 `JOINED` 非 NULL，与 `post_id` 组成唯一索引防重复加入且允许退出后再加入 |

只读统计视图：`v_reservation_stats(reservation_id, venue_id, user_id, booking_date, status, people_count, start_time, end_time)` 与 `v_venue_stats(venue_id, venue_name, venue_type, status)` 由 A 的 Flyway 创建，B 的统计 `JdbcTemplate` 仅 `SELECT`。

![交付物与数据边界](diagrams/01-deliverables-and-boundaries.svg)

## 5. 预约状态机与库存一致性

状态集合：`PENDING → APPROVED → CHECKED_IN → COMPLETED`（主路径），终止分支：

- `PENDING → REJECTED`（管理员拒绝，释放名额）
- `PENDING / APPROVED → CANCELLED`（用户提前取消或管理员强制取消，释放名额）
- `PENDING / APPROVED → EXPIRED`（定时任务：到开始未审、到签到截止时间仍未签到，释放名额）

`reserved_count` 口径：**当前有效占用人数（含 `PENDING/APPROVED/CHECKED_IN/COMPLETED`，不含 `REJECTED/CANCELLED/EXPIRED`）**。因此完成后保留人数作为历史已核销数据，`CHECKED_IN→COMPLETED` 名额变化为 0。

### 两种时段模式

新生成的时段默认独占，预约人数可以大于 1。V4 增加生成列 `occupied_slot_id`，仅独占且为待审核、已通过或已签到的订单会生成时段 ID。唯一索引保证同一时段只有一张有效订单。取消、拒绝或过期后该列为 NULL，允许重约。复合外键核对预约与时段的场地、日期和模式。

原有时段按共享容量迁移。新建时段可指定 `exclusive=false` 选择共享模式，保留条件更新与用户防重约束。锁定场地和时段后重新检查请求幂等键，避免并发重试误报余量不足。独占订单锁定剩余名额，实际人数仍记录在 `reserved_count` 中。

![状态机与核心流程](diagrams/03-core-flows-and-state-machine.svg)

## 6. 并发正确性的三个实战经验（本仓库已实机回归）

1. 创建预约时先使用锁定读获取账号、场地和时段，再开始普通快照查询。修改管理时段先锁定所属场地，保证并发创建的时间窗口不会重叠。
2. **捕获唯一键异常必须在事务外**：在 Spring `@Transactional` 方法内部捕获 `DuplicateKeyException` 后继续查数据并返回，事务可能已被标记 `rollback-only`。本仓库对建单、评价、签到确认使用 `TransactionTemplate`：冲突异常抛出事务边界完成回滚后，在 catch 中查询原单重放或翻译为业务 409。
3. **MapperScan 与 Facade 同名代理**：只允许 `@Mapper` 接口被 MyBatis 扫描，防止业务 Facade 被注册成代理 Mapper Bean。

## 7. 事件与通知映射

所有事件携带 `EventMeta(UUID eventId, OffsetDateTime occurredAt, String traceId)`：

| A 发布的事件 | B 处理逻辑（`AFTER_COMMIT` + `REQUIRES_NEW`） |
|---|---|
| `ReservationApprovedEvent` | 写 `RESERVATION_APPROVED` 通知，文案含场地、日期、时段 |
| `ReservationRejectedEvent` | 写 `RESERVATION_REJECTED` 通知，正文包含 `reason` |
| `ReservationCancelledEvent` | 若 `operatorId != userId`（非本人自己操作）写 `RESERVATION_CANCELLED`；本人自取消不骚扰本人 |
| `ReservationExpiredEvent` | 写 `RESERVATION_EXPIRED` 通知，区分“未审核超时”与“未签到超时” |
| `ReservationCheckedInEvent` | 写 `CHECKIN_SUCCESS` 通知 |

MVP 取舍：进程内 `afterCommit` 在极端宕机瞬间存在极小窗口丢失一条非关键通知，权威预约状态始终可通过预约详情查询；数据库唯一键防止事件处理重试导致重复通知。强可靠“断电不丢消息”可通过二期引入事务发件箱（outbox 表 + 轮询投递）升级，接口契约无需改变。

## 8. 前端架构与鉴权边界

- `src/shared/api/http.ts`：Axios `fetch` 适配器，自动注入 `localStorage['civrs.token']`；只把 `ApiEnvelope.data` 返回给业务；失败规范化成 `ApiError(status, code, message, traceId, fieldErrors)`。
  - 401（排除 `/auth/login`、`/auth/register`）：删除 token 并通过 `setUnauthorizedHandler` 注册的回调跳 `/login`（携带经过 `safeRedirect` 校验的 `redirect`）。
  - 403：保留 token，只提示无权限，不把场管误踢出登录。
- `useAuthStore`：启动时若有 token 调 `/auth/me` 恢复 `CurrentUser`，不信 localStorage 里缓存的角色；权限判断前端只做路由守卫和菜单过滤，后端每个接口独立鉴权。
- 用户端按钮依据 `ReservationDetail.allowedActions`（`CANCEL`、`VIEW_CHECKIN`、`CREATE_REVIEW`）显示。
- 开发环境 Vite 代理把 `Origin` 请求头改写为目标后端地址，避免不同本地端口触发后端 CORS 拦截返回 403；生产 Nginx 同源 `/api/` 代理天然无跨域。

## 9. 角色与负责人同步规则

- `campusIdentity`（`STUDENT`/`TEACHER`）为档案字段；注册时不能传 `roles`，服务端固定授予 `USER`。
- 系统管理员通过 `PUT /admin/venues/{id}/managers` 设置负责人时：
  - 新增负责人自动在 `user_role` 中授予 `VENUE_ADMIN`（JWT 过滤器每次请求从数据库读最新角色，下一请求立即生效）；
  - 被移除且不再负责其他任何场地的用户自动回收 `VENUE_ADMIN`（保留其 `USER` 角色）。
- 保护最后一名启用状态的系统管理员：禁用或移除其最后一个 `SYSTEM_ADMIN` 权限时返回 `409 LAST_SYSTEM_ADMIN`。

![工程与运行落地](diagrams/06-internal-engineering-roadmap.svg)
