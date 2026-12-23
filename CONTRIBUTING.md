# 协作与贡献规范（CONTRIBUTING）

本仓库采用“**契约先行、模块独占写表、公共层单一合并人、PR 交叉评审**”的协作方式。提交代码前请先阅读本文件。

## 1. Git 分支模型

- `main`：可演示/可发布稳定版，只接受经评审的合并并通过 CI；打里程碑 tag（如 `v0.1.0-mvp`）。
- `develop`：日常集成分支，每周集成联调基线。
- 功能分支：`feat/<scope>-<topic>`，例如 `feat/core-cancel-reason`、`feat/portal-checkin-card`。
- 修复分支：`fix/<scope>-<topic>`；热修复合并后须同步回 `develop`。

### Commit Message（Conventional Commits）

格式：`<type>(<scope>): <中文或英文简述>`

- `type`：`feat`、`fix`、`refactor`、`test`、`docs`、`chore`、`contract`。
- `scope`：`core`、`ext`、`portal`、`admin`、`shared`、`contract`、`deploy`。

示例：

```text
feat(core): add idempotent reservation creation and atomic seat reserve
contract(ext): clarify checkin preview response fields
fix(portal): refresh slot availability after SLOT_FULL
```

## 2. CODEOWNERS 与评审规则

1. 将 `.github/CODEOWNERS` 中的 `@github-handle-*` 替换为四位组员真实 GitHub 账号或团队句柄。
2. 在 GitHub 仓库 **Settings → Branches → Branch rulesets / protection rules** 为 `main`、`develop` 开启：
   - Require a pull request before merging；
   - Require approvals：至少 1 人；
   - Require review from Code Owners；
   - Require status checks to pass：勾选 CI 的 `contract-and-unit` 与 `docker-e2e`。
3. 改动 `contracts/openapi/shared.yaml` 或跨模块语义时，必须由提供方和受影响消费方同时 Review。
4. 改动 `web/src/shared/**`（D 负责）若影响 `portal` 公共行为（如 `http` 拦截规则、`auth store` 字段），必须同时邀请 C 评审。

## 3. 契约变更流程（禁止先写代码后补文档）

1. 在 `contracts/openapi/` 对应 Owner 分文件修改接口与 Schema：
   - 删字段、改字段名、改类型、删枚举值、收紧必填/长度均属于**破坏性变更**，默认拒绝；确需变更必须升 `/api/v2` 或四方会议确认并同步所有页面与测试。
   - MVP 内允许新增非必填请求字段、新增响应可选/兼容字段（前端读取要判空）与新增接口。
2. 运行 `cd web && npm run contract:generate`，提交更新后的 `contracts/dist/openapi.yaml` 和 `web/src/shared/api/schema.d.ts`。
3. 后端实现 Controller / DTO，确保 `./mvnw test` 中的 `OpenApiCoverageTest` 通过。
4. 前端使用 `@/shared` 导出的类型（源自 `schema.d.ts`），禁止手改 `schema.d.ts`。

## 4. 后端边界与数据库规则

### 模块与 Mapper

- `modules/core/**` 归 A，`modules/ext/**` 归 B。
- `common/`、`security/` 改动 A 提交、B 必审。
- Mapper 接口必须加 `@Mapper` 注解（`CivrsApplication` 的 `@MapperScan` 只注册带 `@Mapper` 的接口，避免 Facade 接口被误代理）。
- **禁止跨模块注入 Mapper 或直接写对方物理表**。
  - B 查预约快照/改预约状态：只调 `ReservationQueryFacade` / `ReservationCommandFacade`。
  - B 校验场管范围：只调 `VenueAccessFacade`。
  - A 查评分/已评状态：只注入 `ReviewQueryFacade`（用 `ObjectProvider<ReviewQueryFacade>` 避免构造期循环依赖）。
  - B 统计报表：只用 `JdbcTemplate` 查询 A 维护的只读视图 `v_reservation_stats` / `v_venue_stats`，不查询后即写回核心表。

### 事务与并发

- 名额增减只通过 `TimeSlotMapper.reserve` / `release` 条件 UPDATE 执行；禁止“先查 remaining 再普通 UPDATE”。
- 事务内若条件 UPDATE 影响行数为 0 需要重读最新容量/状态分类错误码时，必须使用**锁定读 `selectForUpdate`**，不能用普通快照 `SELECT`（MySQL REPEATABLE READ 会读到事务旧快照）。
- 创建预约使用 `Idempotency-Key`（UUID）+ `request_hash` + `(user_id, idempotency_key)` 唯一索引；同键不同参数报 `409 IDEMPOTENCY_KEY_REUSED`。
- 依赖数据库唯一索引捕获 `DuplicateKeyException` 并做业务重放时，用 `TransactionTemplate` 在外层捕获，确保冲突插入所在事务已完整回滚后再查询已有记录。
- 签到确认在 B 的 `TransactionTemplate` 中调用 A 的 `markCheckedIn`（`Propagation.REQUIRED`）并写 `checkin_record`；捕获 `DuplicateKeyException` 在事务外转换为 `CHECKIN_DUPLICATE`。
- 领域事件监听器使用 `@TransactionalEventListener(AFTER_COMMIT)` 调 `REQUIRES_NEW` 服务写通知，并依赖 `(event_id, notification_type, recipient_id)` 唯一键去重；捕获 `DuplicateKeyException` 不得留在已标记 rollback-only 的内部事务里。

### Flyway 迁移不可变

- 迁移文件位于 `backend/src/main/resources/db/migration/`，命名 `V<序号>__<说明>.sql` 或时间戳版本。
- **任何已合并到 `develop` 的迁移文件一律禁止修改（包括注释）**，否则已建库环境启动时 Flyway checksum 校验失败。发现表结构问题请新增下一个版本 `ALTER TABLE`（如本仓库的 `V3__file_url_default.sql`）。

## 5. 前端目录与组件规则

- 用户端页面只放 `web/src/modules/portal/**`；管理端只放 `web/src/modules/admin/**`。
- 共享请求、登录态、通用组件、状态映射只从 `@/shared` 导入。
- 新接口请求封装在各自模块的 `api.ts`，复用 `http<T>()`，不得新建 Axios 实例或手写 token 拦截器。
- 写操作（创建预约、取消、审核、签到、修改配置）按钮必须有 `pending` 防连点，并携带 `version`（预约创建例外，走幂等键）。
- 后台未读轮询传 `skipErrorToast: true` 并在组件卸载/退出登录时停止定时器和取消在途请求。
- 列表/详情优先根据服务端返回的 `allowedActions` 显示用户操作入口，后端仍是最终裁决者。

## 6. 提交前本地检查清单

```bash
# 后端
cd backend
./mvnw test

# 契约
cd ../web
npm run contract:generate
npx redocly lint ../contracts/openapi/openapi.yaml
git diff --exit-code ../contracts/dist/openapi.yaml src/shared/api/schema.d.ts

# 前端
npm run typecheck
npm run test:unit
npm run build
```

## 7. 联调缺陷反馈模板（群内或 Issue）

```text
【端/页面】例如 C · VenueDetail 预约弹窗
【账号与角色】student01 / USER
【发生时间】2026-12-23 14:05:12（Asia/Shanghai）
【traceId】响应头 X-Trace-Id 或响应体 traceId（必填）
【请求】POST /api/v1/reservations
【脱敏请求体】{"venueId":"...","slotId":"...",...}（禁止粘贴 password、完整 token）
【响应】HTTP 状态 + code + message + fieldErrors
【期望结果】...
【复现步骤】1. ... 2. ... 3. ...
【后端相关日志】（B 同学按 traceId 用 grep 检索 backend 日志后贴出对应片段）
```
