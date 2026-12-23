## 变更说明
<!-- 简要说明做了什么、解决什么问题 -->

## 所属模块与 Owner
- [ ] A · core（iam / venue / slot / reservation）
- [ ] B · ext / deploy（review / notification / announcement / checkin / stats / file / ops）
- [ ] C · portal 用户端
- [ ] D · admin 管理端 / shared 前端基座

## 契约与数据库检查
- [ ] 未修改非本模块 Mapper / 数据表；跨模块调用只走 Facade 接口或领域事件
- [ ] 接口变更已先改 `contracts/openapi/*.yaml` 并运行 `npm run contract:generate`，生成文件一并提交
- [ ] 若涉及 Flyway：只新增未使用过的时间戳版本脚本，没有修改任何已合入的迁移文件
- [ ] 公共前端层 `src/shared` 变更已由 D 评审；影响 portal 时已邀请 C 评审

## 测试与自测证据
- [ ] 后端 `./mvnw test` 通过（或说明本地未运行原因）
- [ ] 前端 `npm run typecheck && npm run test:unit && npm run build` 通过
- [ ] 新增/修改接口覆盖 401/403/404/409 负向场景
- 手工/联调验证步骤与截图（附相关 `traceId`）：

## 风险与回滚方式
<!-- 是否需要重启、清缓存、回滚脚本或特殊演示数据说明 -->
