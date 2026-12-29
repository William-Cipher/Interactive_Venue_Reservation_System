# 部署、配置与运维手册

## 1. 部署拓扑

```text
Browser
   │  HTTP(S) :80（唯一对外端口）
   ▼
Nginx 容器（静态 Vue SPA + location /api/ 反向代理）
   │  proxy_pass http://backend:8080 （末尾无 /，完整保留 /api/v1 路径）
   ▼
Spring Boot 3 容器（backend:8080，仅在 Docker 内部网络）
   ├── JDBC → mysql:3306（仅内部网络，命名卷 mysql_data）
   ├── Redis 协议 → redis:6379（仅内部网络，命名卷 redis_data，AOF 持久化）
   └── 本地文件卷 → /data/uploads（命名卷 uploads_data）
```

- 只有 `nginx` 服务映射宿主机端口（`${HTTP_PORT:-80}:80`）。MySQL、Redis 和 Spring Boot 不映射宿主机端口，外部无法绕过网关直连。
- `web/nginx.conf` 负责 `try_files $uri $uri/ /index.html`（保证直接刷新 `/admin/venues` 或 `/reservations/12` 不 404），并对哈希静态资源设置缓存、`index.html` 设置不缓存。

## 2. Docker Compose 部署步骤

### 2.1 开发 / 课程答辩演示环境

```bash
cp .env.example .env
docker compose up -d --build
docker compose ps
curl -fsS http://localhost/api/v1/health
```

首次启动顺序由 Compose 健康检查保证：`mysql` 健康检查通过后 `backend` 才启动 → Flyway 执行 `V1`~`V4` 建表与视图 → `DataSeeder`/`ExtDataSeeder` 写入演示账号、场地、未来 7 天时段和公告（仅当用户表为空时执行） → `backend` 健康检查通过后 `nginx` 启动。

本地冒烟脚本若需直连 backend（`http://localhost:8080/api/v1`），使用开发覆盖文件：
```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build
```
`docker-compose.dev.yml` 仅给 backend 增加 `8080:8080` 宿主机映射；生产启动不加载该覆盖文件，因此生产只暴露 Nginx 端口。

### 2.2 关闭演示种子数据或全新环境重建

- 若数据库**已经有用户数据**，即使 `APP_SEED_ENABLED=true` 种子逻辑也会自动跳过（幂等保护），不会覆盖现有账号密码。
- 生产环境用覆盖文件：

  ```bash
  # 首次空库需配置 ADMIN_PASSWORD，同时设置数据库密码与随机 JWT_SECRET（至少 32 字节）
  docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
  ```

  `docker-compose.prod.yml` 强制 `APP_SEED_ENABLED=false`，并通过 `${JWT_SECRET:?...}`、`${DB_PASSWORD:?...}` 强制要求环境变量提供密钥，缺失时直接拒绝启动。

生产启动只使用 `docker-compose.yml + docker-compose.prod.yml`，不加载 `docker-compose.dev.yml`；因此 backend 不映射宿主机 8080，只有 Nginx 暴露 `${HTTP_PORT:-80}`。

**Redis 启动依赖**：Compose 中 backend 依赖 Redis 健康检查，Redis 是部署必需组件。应用内 `APP_REDIS_ENABLED=false` 与运行期 Redis 故障降级仅用于本地/演示环境，不替代启动阶段的健康 Redis 要求。

### 2.3 重置演示数据（仅测试环境）

```bash
docker compose down -v
docker compose up -d --build
```

`-v` 会永久删除数据库卷、上传图片卷和 Redis 数据卷，执行前确认无需保留数据。

## 3. 环境变量说明

| 变量 | 默认值 / 来源 | 说明 |
|---|---|---|
| `HTTP_PORT` | `80` | Nginx 映射到宿主机的端口 |
| `DB_PASSWORD` | `.env` 提供 | 应用账号 `civrs` 的数据库密码；生产必须修改 |
| `MYSQL_ROOT_PASSWORD` | `.env` 提供 | MySQL root 密码（仅容器内部和 Compose 健康检查使用） |
| `JWT_SECRET` | 环境变量 | HMAC 签名密钥，UTF-8 编码后**至少 32 字节**（不足启动直接失败）；生产用 `openssl rand -hex 32` 生成 |
| `JWT_EXPIRE_SECONDS` | `86400` | JWT 默认有效期 24 小时 |
| `ADMIN_ACCOUNT` / `ADMIN_PASSWORD` | `admin` / 无 | 关闭演示数据且首次初始化空库时必须提供 12 至 64 位管理员密码 |
| `APP_SEED_ENABLED` | `true`（开发 Compose） | 是否允许空库写入演示数据；生产覆盖文件强制 `false` |
| `APP_TIMEZONE` / JVM TZ | `Asia/Shanghai` | Java、MySQL 容器时区，日期和取消/签到窗口都按此时区计算 |
| `FILE_STORAGE_DIR` | 容器 `/data/uploads` | 图片存储目录，挂在 `uploads_data` 命名卷上 |

### 修改密钥后的影响

- 更换 `JWT_SECRET` 会使所有已签发 JWT 失效，所有用户需要重新登录。
- 更换 `DB_PASSWORD` 必须同时更新 MySQL 中 `civrs` 用户密码或重建空数据卷，否则后端健康检查无法通过。

## 4. 数据库备份与恢复

仓库提供 `deploy/backup.sh`，在 Compose 运行目录执行：

```bash
bash deploy/backup.sh
# 默认备份到 ./backups/civrs_YYYYMMDD_HHMMSS.sql.gz（该目录已加入 .gitignore，不进 Git）
```

备份脚本通过 `docker compose exec -T mysql sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" ...'` 在容器内部读取 root 密码环境变量，避免密码出现在宿主机 `ps` 命令行中，并开启 `--single-transaction` 保证 InnoDB 一致性快照。

恢复（先停止 backend 写入，再恢复并重启）：

```bash
docker compose stop backend
gunzip -c backups/<备份文件>.sql.gz | docker compose exec -T mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" civrs'
docker compose start backend
```

上传图片文件位于命名卷 `uploads_data`（容器路径 `/data/uploads`）。若需连同图片一起备份，可在宿主机执行：

```bash
docker run --rm -v civrs_uploads_data:/data:ro -v "$PWD/backups:/backup" alpine tar czf /backup/uploads-$(date +%Y%m%d).tar.gz -C /data .
```

（若 Compose 项目名非默认 `civrs`，可用 `docker volume ls` 确认实际上传卷名。）

## 5. 日志、`traceId` 与故障排查

### 按 `traceId` 排查

后端 `TraceIdFilter` 给每个请求生成或透传 `X-Trace-Id` 响应头，并写入响应 JSON 的 `traceId` 字段和日志格式（`[traceId]`）。

```bash
docker compose logs --no-color backend | grep "<traceId>"
```

常见启动失败原因：

1. **`JWT_SECRET` 长度不足 32 字节**：`JwtService` 构造时抛错启动失败，加长密钥。
2. **Flyway checksum mismatch（`Migration checksum mismatch`）**：有人修改了已执行的旧迁移文件。严禁改旧文件，只能新增更高版本的迁移；开发临时库可 `down -v` 重建，正式库不可直接清卷。
3. **健康检查一直 starting**：检查 `docker compose logs mysql`（root 密码与数据卷旧密码不一致时常见；旧数据卷仍用第一次初始化密码）和 `docker compose logs backend`（`DB_URL`/账号密码/网络连接）。
4. **页面刷新 404 或接口返回 HTML**：检查是否改动了 Nginx `try_files` 或 `proxy_pass`。`location /api/` 下的 `proxy_pass http://backend:8080;` **末尾绝对不能加 `/`**。
5. **本地 Vite 开发登录返回 403**：确认使用仓库提供的 `web/vite.config.ts`（其中 `proxyReq` 已将 Origin 改为后端地址）。不要用自定义跨域直连绕过 Vite 代理。
6. **上传大于 5MB 的图片**：返回 `413 FILE_TOO_LARGE` JSON；若直接返回 HTML 说明请求未走到后端或修改了 Nginx 配置。

## 6. 生产上线安全清单（课程演示之外）

- [ ] 设置强随机 `JWT_SECRET`，修改所有数据库密码，不使用仓库演示密码。
- [ ] 使用 `docker-compose.prod.yml` 关闭演示种子账号。
- [ ] 在宿主机前置 Nginx/云负载均衡启用 HTTPS（443），只把 HTTP(80) 用于跳转 HTTPS。
- [ ] 修改 `.github/CODEOWNERS` 为真实账号并开启 GitHub 分支保护、Require CI 通过。
- [ ] 配置数据库定时备份与上传卷备份，验证备份文件确实能恢复。
- [ ] 禁用或限制公网访问 `/api/v1/api-docs`（若不希望暴露接口结构，可在生产 Nginx 中对该 location 返回 403，但需同步关闭 CI 的运行期契约检查步骤或仅内网执行）。
