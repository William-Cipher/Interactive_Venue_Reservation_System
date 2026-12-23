# CIVRS · 校园互动场地预约系统

> **Campus Interactive Venue Reservation System (CIVRS)**
> 面向 4 人小组分工设计的校园场地预约 MVP：前后端分离、OpenAPI 契约先行、RBAC + 场地负责人数据范围、数据库原子占座、审核通知、二维码签到、评价与统计。

![总体规划蓝图](docs/diagrams/00-master-blueprint.svg)

## 1. 技术栈与当前状态

| 层 | 技术栈 |
|---|---|
| 后端 | Spring Boot **3.5.16**、Java **17（编译 target）**、MyBatis-Plus 3.5.19、Spring Security + JWT（JJWT 0.12）、Bean Validation、Springdoc OpenAPI、Flyway（含 `flyway-mysql`） |
| 数据与缓存 | MySQL 8.0（事务与唯一索引为正确性权威）、Redis 7（登录失败限流、定时任务互斥锁） |
| 前端 | Vue 3.5 + TypeScript + Vite 8、Element Plus、Pinia、Vue Router、Axios（fetch 适配器）、ECharts 5、`qrcode` |
| 测试与契约 | JUnit 5、Mockito/Spring Test 依赖、Vitest + MSW、Playwright、OpenAPI 3.0.3 + Redocly + `openapi-typescript` |
| 部署 | Docker Compose（`mysql`、`redis`、`backend`、`nginx` 四服务）、Nginx 同源反向代理与 SPA 回退、GitHub Actions 双层 CI |

本仓库已完成的**本机实测**：

- 后端 `./mvnw clean package` 通过（9 个测试通过，包含全部 17 个 Controller 与 OpenAPI **48 个端点**严格一致测试）。
- 前端 `npm run typecheck`、`npm run test:unit`（6 个测试通过）和 `npm run build` 全部通过。
- 使用本机 MySQL 8.0.46 的独立临时实例（3307 端口、独立数据目录）跑过：Flyway V1~V3 迁移、种子数据、**完整 HTTP 业务冒烟**（并发 6 抢 3 精确 3 成功 3 `SLOT_FULL`、幂等重放、取消重约、审核通知落库、签到流转、防越权、统计一致性）、完成态后的**评价→均分回填→防重复评价**闭环、**图片上传 + 公开读取 + SVG 拒绝**。
- 使用 Chrome + Vite 代理对接真实后端跑通 UI 端到端：学生登录/选时段/提交预约 → 管理员在审核台点击通过 → 统计看板 ECharts 渲染 → 学生刷新看到“已通过”并收到通知（0 页面运行时错误）。

> 说明：当前生成仓库的本机没有 Docker 命令，因此 Docker Compose 与浏览器 E2E 的容器联调已通过静态配置审查，并内置在 `.github/workflows/ci.yml` 的 `docker-e2e` 任务中，推送到 GitHub 后会在托管 Docker 环境自动实跑。仓库不提交任何构建产物、`node_modules`、`target` 或真实 `.env`。

## 2. 四人分工与代码边界

| 成员 | 主责模块与代码目录 | 独占写数据表 / 目录 | 备份 |
|---|---|---|---|
| **A · 后端核心** | `backend/.../modules/core/{iam,venue,slot,reservation}`、`security`、`common`、核心 OpenAPI、Flyway 核心表与视图、Java Facade 与领域事件 | `user_account`、`user_role`、`venue`、`venue_manager`、`time_slot`、`reservation`、`approval_log`；核心迁移合并审查权 | B |
| **B · 后端扩展与运维** | `backend/.../modules/ext/{review,notification,announcement,checkin,stats,file}`、Docker Compose、Nginx、CI、备份脚本 | `review`、`notification`、`announcement`、`checkin_record`、`file_object` | A |
| **C · 前端用户端** | `web/src/modules/portal/**`（登录注册、场地/时段、预约、签到二维码、评价、通知公告） | `modules/portal` 合并权；导出 `portalRoutes` | D |
| **D · 管理端与共享基座** | `web/src/modules/admin/**`、`web/src/shared/**`、路由守卫、生成类型、UI 规范与 Playwright 框架 | `modules/admin` 与 `src/shared` 唯一合并人；汇总公开路由 | C |

关键边界规则：

1. **跨后端模块调用只走 `core.api` / `ext.api` 中的 Facade 接口或 Spring 领域事件**，禁止注入对方 Mapper，禁止同进程 `localhost` HTTP 自调用。
2. **签到状态修改只由 A 执行**：B 的 `CheckinService.confirm` 开启事务（`TransactionTemplate`），校验场管归属后调用 A 的 `markCheckedIn`（`REQUIRED` 加入同一事务），再写 `checkin_record`；任一失败整体回滚。
3. **前端公共层 D 单一合并**：C/D 只从 `@/shared`（barrel）导入公共能力；跨模块只从 `modules/portal` 或 `modules/admin` 的 `index.ts` 导入公开路由。

完整设计与 SVG 图见下方[文档与架构图](#7-文档与架构图)。

## 3. 仓库目录结构

```text
civrs/
├── contracts/
│   ├── openapi/                 # 契约源文件：shared / core-user / core-admin / ext + 根入口
│   └── dist/openapi.yaml        # Redocly 打包产物（提交入库，供类型生成与契约测试）
├── backend/
│   ├── .mvn/wrapper/            # Maven Wrapper（无需本机预装 mvn）
│   ├── mvnw / mvnw.cmd
│   ├── Dockerfile               # 两阶段 Maven 构建 + JRE17 运行镜像（含 curl 健康检查）
│   ├── pom.xml                  # Spring Boot 3.5.16 / Java 17 release
│   └── src/
│       ├── main/java/com/civrs/ # common / security / modules.core / modules.ext
│       ├── main/resources/      # application.yml + db/migration/V1,V2,V3
│       └── test/java/           # 规则、JWT、通用协议、48 端点契约覆盖测试
├── web/
│   ├── Dockerfile               # Node22 构建 + Nginx1.27 运行镜像
│   ├── nginx.conf               # SPA 回退与 /api/ 反向代理（proxy_pass 不带尾斜杠）
│   ├── package.json / package-lock.json
│   ├── playwright.config.ts / e2e/
│   └── src/
│       ├── shared/              # D 唯一维护：http、auth store、组件、枚举、生成 schema.d.ts
│       ├── modules/portal/      # C 维护：用户端页面与 routes.ts
│       └── modules/admin/       # D 维护：管理端页面与 routes.ts
├── scripts/
│   ├── smoke-test.mjs           # 纯 HTTP 业务冒烟（并发/幂等/审核/通知/签到/RBAC/统计）
│   ├── smoke-review.mjs         # 完成态后的评价闭环与防重冒烟
│   └── check-runtime-openapi.mjs# 运行中的 Springdoc 与打包 OpenAPI 48 端点对比
├── deploy/backup.sh             # MySQL 备份脚本（使用容器内环境变量，不在命令行暴露密码）
├── docs/
│   ├── architecture.md / api-conventions.md / deployment.md
│   └── diagrams/*.svg           # 7 张高清矢量设计图
├── .github/                     # GitHub Actions CI、CODEOWNERS、PR 模板
├── docker-compose.yml           # 一键启动 4 个服务（仅 Nginx 暴露端口）
├── docker-compose.prod.yml      # 生产覆盖：关闭种子数据、强制环境变量密钥
└── .env.example                 # 配置模板（不含真实密钥）
```

## 4. 快速启动

### 方式 A：Docker Compose 一键运行（推荐）

前置要求：安装 Docker Desktop（或 Docker Engine + Compose v2）与 Git。

```bash
# 1. 复制环境变量模板（首次必须；如有冲突可改 HTTP_PORT）
cp .env.example .env          # Windows PowerShell 可执行: Copy-Item .env.example .env

# 2. 构建并启动全部服务（MySQL / Redis / Spring Boot / Nginx）
docker compose up -d --build

# 3. 查看健康与日志
docker compose ps
docker compose logs -f backend
```

浏览器打开 **http://localhost**（若 `.env` 中 `HTTP_PORT` 改为其他端口则访问对应端口）。

常用运维命令：

```bash
docker compose ps
docker compose logs --tail=200 backend
docker compose down          # 停止但保留数据卷
docker compose down -v       # 危险：同时删除数据库与上传文件卷，仅重置演示环境时使用
```

### 方式 B：本地开发运行（不用 Docker）

前置要求：JDK 17+（JDK 21/25 亦可；本地已用 JDK 27 编译 `--release 17` 实测通过）、Node.js 22、本机 MySQL 8.0；Redis 可选（无 Redis 时登录限流自动降级放行、定时任务降级单实例执行，业务正确性仍由数据库保证）。

1. 在 MySQL 中创建数据库：

   ```sql
   CREATE DATABASE civrs CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

2. 启动后端（默认端口 `8080`，首次自动 Flyway 建表并写入演示账号；默认数据源为 `civrs / civrs_dev_password`，可用环境变量覆盖）：

   ```bash
   cd backend
   # 如你的 MySQL root 密码或账号不同，先设置环境变量（bash 示例）：
   export DB_URL='jdbc:mysql://localhost:3306/civrs?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
   export DB_USERNAME=root
   export DB_PASSWORD='你的本地密码'
   ./mvnw spring-boot:run
   # Windows CMD 使用: mvnw.cmd spring-boot:run
   ```

   健康检查：`http://localhost:8080/api/v1/health`；运行期 Springdoc JSON：`http://localhost:8080/api/v1/api-docs`；本地直接访问后端时 Swagger UI：`http://localhost:8080/swagger-ui.html`。

3. 启动前端开发服务器（默认端口 `5173`，代理 `/api` 到 `http://localhost:8080`）：

   ```bash
   cd web
   npm ci
   npm run dev
   ```

   若后端运行在自定义端口，使用 `VITE_DEV_PROXY_TARGET=http://localhost:18080 npm run dev`。Vite 代理会将浏览器 `Origin` 重写为后端地址，避免开发代理场景触发跨域 403。

### 演示账号（仅在 `APP_SEED_ENABLED=true` 且空库首次启动时创建）

| 账号 | 密码 | 角色与说明 |
|---|---|---|
| `admin` | `Admin@123456` | `SYSTEM_ADMIN` + `USER`，可管理全部场地、用户、审核、公告、统计 |
| `venueadmin` | `Admin@123456` | `VENUE_ADMIN` + `USER`，负责种子中的“图书馆研讨室 A201”和“风雨操场羽毛球场 1 号”，仅能看到/审核负责场地 |
| `student01` | `User@123456` | `USER`，学生演示账号 |
| `teacher01` | `User@123456` | `USER`（`campusIdentity=TEACHER`），教师演示账号 |

> **安全提示**：以上密码只用于课程演示与本地测试。部署到公网或正式环境前，使用 `docker-compose.prod.yml`（默认关闭种子数据）并在 `.env` 中设置高强度 `JWT_SECRET`、数据库密码与 HTTPS。

## 5. 契约先行开发流程

契约源文件位于 `contracts/openapi/`：

- `shared.yaml`：公共 Schema、错误响应组件与 `bearerAuth` 安全方案（A 提案、四人评审）。
- `core-user.yaml`：A→C 的 10 个用户核心接口。
- `core-admin.yaml`：A→D 的 18 个管理核心接口。
- `ext.yaml`：B 提供的 20 个扩展/管理/公共运维接口（合计 **48 个操作**）。

修改契约后执行：

```bash
cd web
npm ci
npm run contract:generate   # 打包到 contracts/dist/openapi.yaml，并生成 web/src/shared/api/schema.d.ts
npx redocly lint ../contracts/openapi/openapi.yaml
cd ../backend
./mvnw test                 # OpenApiCoverageTest 会检查 Controller 映射与 OpenAPI 48 个端点完全一致
```

生成的 `contracts/dist/openapi.yaml` 与 `schema.d.ts` **必须一起提交**。CI 会重新生成并检查 `git diff` 为空，防止改了 YAML 忘提交生成物。

## 6. 测试与集成冒烟

本地单元/契约测试：

```bash
cd backend && ./mvnw clean package
cd ../web && npm run typecheck && npm run test:unit && npm run build
```

针对已启动的测试环境运行集成冒烟（**建议只在全新种子库/测试库执行**，脚本会创建带随机后缀的测试用户与场地）：

```bash
# 1. 主 HTTP 冒烟（需 backend 已启动并写入种子账号 admin/student01）
SMOKE_BASE_URL=http://localhost/api/v1 SMOKE_STATE_FILE=/tmp/civrs-smoke.json node scripts/smoke-test.mjs

# 2. 用 SQL 将主冒烟刚完成签到的预约设为 COMPLETED（模拟时段结束），然后运行评价闭环
#    RID 从 SMOKE_STATE_FILE 中读取 reservationId
#    MySQL 执行: UPDATE reservation SET status='COMPLETED', version=version+1 WHERE id=<RID>;
SMOKE_BASE_URL=http://localhost/api/v1 SMOKE_STATE_FILE=/tmp/civrs-smoke.json node scripts/smoke-review.mjs
```

浏览器 E2E（需要先运行 `cd web && npx playwright install chromium`）：

```bash
cd web
E2E_BASE_URL=http://localhost npm run test:e2e   # 指向 Compose Nginx；未设置 E2E_BASE_URL 时集成测试自动跳过
```

## 7. 文档与架构图

| 文档 / 图 | 内容 |
|---|---|
| [docs/architecture.md](docs/architecture.md) | 总体架构、四人边界、模块接口签名、表所有权、状态机与事务设计 |
| [docs/api-conventions.md](docs/api-conventions.md) | 响应信封、分页、ID、时间、角色/枚举、错误码、前端拦截规则 |
| [docs/deployment.md](docs/deployment.md) | Compose 部署、环境变量、生产加固、备份恢复、故障排查 |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Git 分支/提交/PR、CODEOWNERS、Flyway 不可变规则、联调缺陷模板 |
| `00-master-blueprint.svg` | 总体规划蓝图 |
| `01-deliverables-and-boundaries.svg` | 四人交付物与边界 |
| `02-interface-matrix-and-wire-spec.svg` | 接口矩阵与通用协议 |
| `03-core-flows-and-state-machine.svg` | 核心流程与状态机 |
| `04-user-rest-apis.svg` | 用户端 REST 详表 |
| `05-admin-rest-apis.svg` | 管理端 REST 详表 |
| `06-internal-engineering-roadmap.svg` | 内部接口与工程落地 |

全部 SVG 位于 [`docs/diagrams/`](docs/diagrams/)，GitHub 仓库页面可直接预览。
