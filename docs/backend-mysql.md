# 场地预约后端与 MySQL 联调

## 本机运行

在项目根目录打开 PowerShell。当前项目的后端监听 `127.0.0.1:8080`，独立 MySQL 监听 `127.0.0.1:13306`，库名和应用用户名均为 `civrs`。脚本不修改电脑上已安装的 MySQL 服务。所有时间以北京时间为准。

```powershell
.\scripts\local.ps1 Status
.\scripts\local.ps1 Start
.\scripts\local.ps1 Stop
# 修改代码后，在停止状态下重新打包并启动
.\scripts\local.ps1 Start -Rebuild
```

- [接口调试](http://127.0.0.1:8080/swagger-ui/index.html) 可直接测试登录。登录后复制响应中的 `data.accessToken`，在 **Authorize** 中只粘贴令牌即可。
- [健康检查](http://127.0.0.1:8080/api/v1/health) 需要应用初始化完成并能查询 MySQL。[公开场地列表](http://127.0.0.1:8080/api/v1/venues) 可直接查看返回结构。
- 用 MySQL Workbench 时选择 TCP/IP，连接上面的地址和端口。运行以下命令可在本机查看应用数据库密码。请勿将整个凭据文件发给其他人。

```powershell
(Get-Content .\integration-mysql\credentials.local -Raw | ConvertFrom-Json).password
```

脚本将数据目录、随机密码、JWT 密钥和运行日志保存在 Git 忽略的 `integration-mysql/`。每台电脑会生成自己的凭据。只需数据库时可运行 `.\scripts\local.ps1 Database`。开发脚本仅监听本机，关闭 Redis 缓存和登录限流，自动过期任务在单实例执行。Compose 会启用 Redis。

| 登录账号 | 演示密码 | 可操作范围 |
|---|---|---|
| `student01` | `User@123456` | 提交预约、取消、自助签到和评价 |
| `teacher01` | `User@123456` | 教师档案，预约权限与学生相同 |
| `venueadmin` | `Admin@123456` | 研讨室和羽毛球场的预约、签到、时段、统计 |
| `admin` | `Admin@123456` | 系统管理、所有场地和审批 |

## 其他电脑首次启动

- Docker Compose 方式需要在项目根目录复制 `.env.example` 为 `.env`，再执行 `docker compose up -d --build`。默认网关为 [本机首页](http://localhost/)。演示环境不要暴露到公网。
- Windows 本地方式需要 JDK 17+ 和 MySQL 8.0.16+，推荐 8.0.46。脚本优先使用 `integration-mysql/mysql-8*-winx64/bin`，也支持 PATH 中的 `mysqld.exe` 或 `-MySqlBin 'C:\path\to\mysql\bin'`。首次运行会用 Maven 或项目的 Maven Wrapper 打包。
- 使用已有 MySQL 时先执行 [建库脚本](../deploy/mysql/create-database.sql)，为应用账号授予该库的建表、建视图、索引、外键和读写权限。设置环境变量 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`JWT_SECRET` 后，在 `backend` 目录运行 `.\mvnw.cmd spring-boot:run`。无 Redis 时设置 `APP_REDIS_ENABLED=false`。数据库连接示例为 `jdbc:mysql://127.0.0.1:3306/civrs?serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true`，仅供本机使用。
- 关闭演示数据时设置 `APP_SEED_ENABLED=false`，在首次空库启动时设置 `ADMIN_ACCOUNT` 和 `ADMIN_PASSWORD`。密码长度为 12 至 64 个字符，UTF-8 最多 72 字节。此时只创建系统管理员。后续启动不会重置任何密码。
- 前端从 `web` 目录运行 `npm ci` 和 `npm run dev`，Vite 已配置 `/api` 代理。应用接口从 `/api/v1` 开始。

## 数据库结构与检查

[Flyway 迁移目录](../backend/src/main/resources/db/migration) 是建表和升级的来源。新库启动时自动执行 V1 至 V4，旧库按版本向前升级。已有数据升级前建议备份，检查是否存在孤立外键、超额占用或非法状态。MySQL 的 DDL 可能分步提交，升级中断时先查明失败原因。

| 表 | 用途 |
|---|---|
| `user_account`、`user_role`、`venue_manager` | 账号、角色和场地管理范围 |
| `venue`、`time_slot` | 开放时间、日期、时段模式、容量和已占人数 |
| `reservation`、`approval_log` | 预约快照、幂等键、状态变化、操作人和理由 |
| `checkin_record`、`review` | 一单一次签到和一次评价，评分范围 1 至 5 |
| `announcement`、`notification`、`file_object` | 公告、个人通知、上传文件元数据 |

选择目标库后执行 [只读核对脚本](../deploy/mysql/verify.sql)。脚本先显示版本与数量，再检查占用人数、时段重叠、签到状态和评价归属。正常情况下最后四个查询都没有结果。另有两个统计视图和 Flyway 自己的版本表。

若收到单独导出的 `civrs-demo.sql`，可在 MySQL 客户端中选择一个全新空库后导入。文件含演示账号、导出时的场地和固定日期时段，以及对应的 Flyway 版本记录。不要导入已初始化的库。平时建议直接启动后端，让首次初始化按当天日期生成 7 天的演示时段。之后可在时段管理中批量补充日期。

## 前端接口要点

以 [OpenAPI 完整契约](../contracts/dist/openapi.yaml) 和 [生成的 TypeScript 类型](../web/src/shared/api/schema.d.ts) 为准。下表路径省略公共前缀 `/api/v1`。ID 使用字符串，修改时使用最近一次查询返回的整数 `version`。登录有效期默认 24 小时。

| 操作 | 请求与规则 |
|---|---|
| 浏览 | `GET /venues?name=研讨室&location=图书馆`、`GET /venues/{id}/slots?date=YYYY-MM-DD`、`GET /announcements` 允许匿名访问 |
| 生成时段 | `POST /admin/slots/batch` 的 `windows[].exclusive` 默认 true。传 false 可让多人共享，人数之和不能超过容量 |
| 提交预约 | `POST /reservations` 必须带 `Idempotency-Key` 请求头。新操作生成 UUID，网络重试沿用同一值，提交内容须保持一致 |
| 审核 | `POST /admin/reservations/{id}/approve` 传 version。驳回使用 `/reject` 另传 reason。管理员不能审批自己的预约 |
| 取消 | `POST /reservations/{id}/cancel` 传 version。待审核可随时取消，已通过按场地规则执行，演示场地提前 120 分钟截止 |
| 自助签到 | `POST /reservations/{id}/checkin` 传 version。预约本人可在开始前 15 分钟至开始后 30 分钟内操作，最晚至时段结束。管理员核销接口 `POST /admin/checkins` 同样生效 |
| 过期与评价 | 开始时未审核、签到超时分别自动过期。已签到的预约结束后自动完成，默认每 30 秒扫描。仅本人可通过 `POST /reviews` 评价一次 |
| 查看用户记录 | `GET /admin/reservations?userId=3` 限制在当前管理员负责的场地内 |
| 删除 | `DELETE /admin/slots/{id}?version=0`、`DELETE /admin/venues/{id}?version=0`。示例版本为 0。删除场地需系统管理员权限，同时移除空时段和负责人关系。有历史预约时返回 409，可改为关闭 |
| 统计 | `GET /admin/stats/overview?from=YYYY-MM-DD&to=YYYY-MM-DD` 最多 92 天。保留原始预约总量和排名，新增 `activeByVenue`、`popularSlots`、`completionRate` |

有效预约数统计待审核和已通过。热门时段按日期、起止时间汇总这两类和已签到、已完成记录，取前 10 项。完成率只计已结束时段，以已完成数除以已完成、已拒绝、已取消之和，分母为零时返回 0。

## 回归测试

在 `backend` 下执行 `.\mvnw.cmd test`。若另建专用空库 `civrs_no_demo` 并为测试账号授权，可设置 `CIVRS_IT_DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 一并执行 MySQL 集成测试。测试会保留该库的迁移历史和一个测试管理员，业务样本在事务结束后回滚。

完整 HTTP 回归需要另一个启用演示数据的测试实例，会新增测试用户、场地、预约和公告。以下示例使用独立的 18080 端口。测试会等待真实定时任务完成预约。

```powershell
$env:SMOKE_BASE_URL = 'http://127.0.0.1:18080/api/v1'
$env:RUNTIME_SPEC_URL = "$env:SMOKE_BASE_URL/api-docs"
$env:SMOKE_USERS = '50'
node scripts/check-runtime-openapi.mjs
node scripts/smoke-test.mjs
node scripts/smoke-review.mjs
```
