# Enterprise Ontology Platform

本体驱动的企业语义层：把数据源映射成业务对象与关系，再在其上提供语义查询、图遍历、规则/指标/状态机、三层权限、面向外部 Agent 的 MCP 工具暴露与受控动作执行、多租户隔离。本仓库不包含 Agent 智能体运行时与编排逻辑，智能体侧编排在 agentos-platform。

- 后端：Java 21 · Maven 多模块（Spring Boot 3.3.5 BOM 管理依赖）
- 前端：React 18 · TypeScript · Ant Design · React Flow（`studio-web`）
- Agent 接入：MCP Server + Python / TypeScript SDK
- 可观测：OpenTelemetry
- 存储：PostgreSQL（元数据/实例）、H2（测试与本地场景）、MySQL 连接器

---

## 一、快速开始（Quick Start）

### 1. 前置条件

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | `maven.compiler.release=21` |
| Maven | 3.9+ | 多模块构建 |
| Node.js | 20+ | `studio-web` 与 TS SDK |
| Python | 3.10+ | Python SDK 单测 |
| Docker | 可选 | 仅真实 PostgreSQL 的租户 RLS 验收需要 |

### 2. 克隆与构建

```powershell
git clone https://github.com/jackbon-cyber/ontology-platform.git
cd ontology-platform
mvn -o clean verify
```

> `-o` 表示离线模式，依赖已在本机仓库时更快；首次构建去掉 `-o` 让 Maven 拉取依赖。

### 3. 一键端到端验收

```powershell
node scripts/verify-e2e.js
```

脚本按顺序执行（任一步失败即停并打印失败命令）：

1. `mvn -o verify`（后端全量单测 + 13 步集成测试）
2. `npm run typecheck`（`studio-web`）
3. `npm test`（`studio-web`）
4. `python -m unittest discover -s tests`（`platform-agent/sdk/python`）

成功标志：

```text
ALL E2E CHECKS PASSED
```

---

## 二、接入手册（Integration Guide）

### 1. 接入方式总览

| 方式 | 位置 | 用途 |
|---|---|---|
| REST | `platform-agent/.../mcp/SdkClient.java` | 平台主入口，MCP 与 SDK 的语义来源 |
| MCP Server | `platform-agent/.../mcp/McpServer.java` | Agent 工具调用 |
| Python SDK | `platform-agent/sdk/python/ontology_sdk/` | 轻量 HTTP 转发 |
| TypeScript SDK | `platform-agent/sdk/typescript/src/` | 轻量 HTTP 转发 |

SDK 只转发 HTTP，不实现业务语义：REST / MCP / SDK 共用同一后端实现，避免多语言客户端行为分叉。

### 2. MCP 的 12 个标准工具

```
query_objects, get_object, traverse_graph, compute_metric,
evaluate_rule, transition_state, execute_action, build_context,
list_object_types, profile_data, resolve_identity, get_model_diff
```

调用示例：

```java
McpServer server = new McpServer(businessService);
McpResult result = server.call("build_context", Map.of("task", "...", "workspace_id", "ws-a"));
```

### 3. Python SDK

```python
from ontology_sdk.client import OntologyClient

client = OntologyClient(base_url="http://127.0.0.1:8080", transport=my_http_transport)
client.build_context(task="找出华东高风险客户", workspace_id="ws-a")
client.execute_action(action_id="CreateFollowUp", idempotency_key="key-1")
```

- `transport` 由调用方注入，SDK 不绑定具体 HTTP 库。
- 对应 REST：`POST /context/build`、`POST /actions/execute`。

### 4. TypeScript SDK

```powershell
cd platform-agent/sdk/typescript
npm install
npm test
```

### 5. 接入手册要点

- **权限**：Agent 不默认拥有管理员权限，必须先经 `AgentRegistry` 登记并授予对象类型读权限与动作执行权限。
- **幂等**：动作执行必须带 `idempotency_key`，重复提交只生效一次。
- **租户**：多租户部署时，租户由服务端会话解析，客户端传入的 `tenant_id` 请求头一律被忽略。

---

## 三、操作手册（Operations Manual）

### 1. 启动顺序

服务模块：`platform-app`（Spring Boot，REST + MCP 入口）。

```powershell
# 前置：JDK 21（本机 JAVA_HOME=...jdk-21），Maven 3.9+
$env:JAVA_HOME           # 必须是 21；PATH 上的 java 可能是 17

# 步骤 1：编译并安装全部模块
mvn -o clean install -DskipTests

# 步骤 2：打包可执行 jar
mvn -pl platform-app verify

# 步骤 3：启动服务（默认端口 8080）
java -jar platform-app\target\platform-app-0.1.0-SNAPSHOT-exec.jar

# 或指定端口
java -jar platform-app\target\platform-app-0.1.0-SNAPSHOT-exec.jar --server.port=18080
```

> `java -jar` 必须用 JDK 21 解释器；直接用 PATH 上的 `java`（可能是 17）会报
> `UnsupportedClassVersionError: class file version 65.0`。

启动成功标志：

```text
Tomcat started on port 18080 (http) with context path '/'
Started OntologyPlatformApplication in 3.135 seconds
```

### 2. 调用已启动的服务

```powershell
# 构建上下文
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:18080/api/context/build' `
  -ContentType 'application/json' `
  -Body '{"task":"找出华东高风险客户","workspace_id":"ws-a"}'

# 列出 MCP 工具（12 个）
Invoke-RestMethod -Uri 'http://127.0.0.1:18080/api/mcp/tools'

# 调用 MCP 工具
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:18080/api/mcp/call' `
  -ContentType 'application/json' `
  -Body '{"tool":"build_context","arguments":{"task":"分析客户","workspace_id":"ws-a"}}'

# 执行动作
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:18080/api/actions/execute' `
  -ContentType 'application/json' `
  -Body '{"action_id":"CreateFollowUp","idempotency_key":"key-1"}'
```

实测响应：

```text
workspaceId=ws-a  modelVersion=ontology-v3  stages=9
tool_count=12
mcp_success=True
action_status=SUCCEEDED
```

### 3. REST 端点一览

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/context/build` | 构建上下文包（9 阶段） |
| POST | `/api/actions/execute` | 执行动作（高风险先审批） |
| GET | `/api/mcp/tools` | 列出 MCP 标准工具 |
| POST | `/api/mcp/call` | 调用 MCP 工具 |
| GET | `/api/model/object-types` | Studio 左栏：对象类型列表 |
| GET | `/api/model/object-types/{id}` | Studio 中栏：对象类型详情 |
| GET | `/api/model/validation` | Studio 右栏：模型校验 |
| GET | `/api/model/publish-preview` | Studio 右栏：发布前变更与影响 |
| POST | `/api/model/object-types/{id}/properties` | 覆盖某对象类型的属性，或新增单个属性 |
| PUT | `/api/model/object-types/{id}/properties/{name}` | 修改属性类型 |
| DELETE | `/api/model/object-types/{id}/properties/{name}` | 删除属性；被规则/智能体引用时返回 409 并列出依赖方 |
| GET/POST | `/api/model/relationship-types` | 关系类型列表 / 新建或更新 |
| GET/DELETE | `/api/model/relationship-types/{id}` | 关系类型详情 / 删除 |
| POST | `/api/model/relationship-instances` | 录入关系实例（两端对象必须存在） |
| GET | `/api/model/relationship-instances?objectId=` | 按对象查询关系实例 |
| GET | `/api/model/relationship-graph` | 图视图：对象类型节点 + 关系类型边 |
| GET/POST | `/api/model/events` | 事件定义列表 / 新建（重名 409） |
| GET | `/api/model/events/{id}` | 事件定义详情 |
| PUT | `/api/model/events/{id}/payload` | 合并修改载荷 Schema |
| POST | `/api/model/events/{id}/publish` | 发布一次事件 |
| GET | `/api/model/events/{id}/publications` | 事件发布记录 |
| GET | `/api/model/rules` | 规则列表 |
| PUT | `/api/model/rules/{name}` | 修改规则表达式（语法非法 400，原值不变） |
| POST | `/api/model/rules/{name}/evaluate` | 用给定事实评估规则 |
| GET | `/api/model/actions` | 可执行动作清单 |
| POST | `/api/model/actions/{id}/execute` | 触发动作（需幂等键） |
| POST | `/api/model/publish` | 将当前草稿发布为基线版本 |

> `/api/model/*` 均支持 `?workspace=<id>` 参数，默认 `ws-a`；模型按 Workspace 隔离。

> **写操作需要身份**：`POST/PUT/DELETE /api/model/*` 统一经过 RBAC 拦截器，
> 请求头需带 `X-Actor-Role: editor`（或 `admin`）与 `X-Actor-Id`，否则返回 403。
> 读操作（GET）不需要。错误响应统一为 `{"status": 400, "message": "..."}`。

> **Java 层审批查询**：`platform-action` 的 `ApprovalWorkflow` 提供 `pendingTickets()`（待审列表，含单据详情）
> 与 `ticket(id)`（按 id 查单）供编排方使用；`pending()` 返回的 id 列表不含已拒绝单。

### 4. 前端

```powershell
cd studio-web
npm install
npm run typecheck
npm test
npm run build
npx vite preview
```

前端通过 REST 调用后端，地址由环境变量注入（默认 `http://127.0.0.1:8080`、Workspace `ws-a`）：

```powershell
# 先后端：java -jar platform-app\target\platform-app-0.1.0-SNAPSHOT-exec.jar --server.port=18080
# 再前端：把 API 地址指向后端
$env:VITE_API_BASE_URL="http://127.0.0.1:18080"
$env:VITE_WORKSPACE_ID="ws-a"
cd studio-web; npx vite --port 15173
```

浏览器打开 `http://localhost:15173/` 后可验证：

- 左栏列出对象类型（来自 `/api/model/object-types`）；后端不可达时显示错误态与「重试」，而不是空列表；
- 点击某项，中栏显示标识、名称与属性数（来自 `/api/model/object-types/{id}`）；
- 中栏标签页覆盖本体的五要素：**对象与属性**、**关系**、**关系图**（`@xyflow/react` 渲染）、**事件**、**规则与动作**；
- 右栏显示校验结果（`/api/model/validation`），有错误时点条目可跳到对应对象；
- 点击「发布确认」弹出变更摘要与受影响清单（`/api/model/publish-preview`）。

上面的浏览器操作已脚本化，可一键复跑（自动拉起后端与前端、真实点击、失败即非 0 退出）：

```powershell
cd studio-web
npm run e2e
```

成功标志：`STUDIO E2E: ALL CHECKS PASSED`，截图保存在 `target/e2e-screenshots/studio-e2e.png`。

### 5. Studio 五要素持久化验收（真实 PostgreSQL）

`002_studio_entities.sql` 建立关系类型、关系实例、事件定义与事件发布四张表，
并沿用 001 的租户 RLS 策略。两条验收路径：

```powershell
# 路径 1：SQL 层断言（约束、RLS、只追加、可重复执行）
docker run -d --name ontology-pg -e POSTGRES_PASSWORD=postgres `
  -e POSTGRES_DB=ontology -p 55432:5432 postgres:16
# 依次执行 001、002，再执行验收脚本
docker cp platform-model\src\main\resources\migrations\001_tenant_isolation.sql ontology-pg:/m1.sql
docker cp platform-model\src\main\resources\migrations\002_studio_entities.sql ontology-pg:/m2.sql
docker cp scripts\studio-persistence-e2e.sql ontology-pg:/e2e.sql
docker exec ontology-pg psql -U postgres -d ontology -v ON_ERROR_STOP=1 -f /m1.sql
docker exec ontology-pg psql -U postgres -d ontology -v ON_ERROR_STOP=1 -f /m2.sql
docker exec ontology-pg psql -U postgres -d ontology -v ON_ERROR_STOP=1 -f /e2e.sql

# 路径 2：JDBC 仓储与内存实现跑同一套契约
$env:ONTOLOGY_PG_URL="jdbc:postgresql://127.0.0.1:55432/ontology"
$env:ONTOLOGY_PG_USER="postgres"; $env:ONTOLOGY_PG_PASSWORD="postgres"
mvn -o verify -pl platform-model
```

成功标志：SQL 层输出 `STUDIO PERSISTENCE E2E: ALL ASSERTIONS PASSED`；
未配置 `ONTOLOGY_PG_URL` 时 JDBC 契约测试自动跳过而不是失败。

> 后端已开启 CORS（`WebCorsConfiguration`，仅放行本机来源）。
> 前端 `fetch` 必须在构造时绑定 `globalThis`，否则浏览器会抛 `Illegal invocation`。
> Vite 在 Windows 上默认只监听 IPv6 `::1`；联调脚本显式使用 `--host 127.0.0.1`，避免浏览器解析到 IPv4 时连接被拒。

### 5. 只跑 13 步业务闭环场景

场景：找出华东地区逾期超过 30 天的高风险客户 → 分析未付款订单 → 建跟进任务 → 限制授信。

```powershell
mvn -o verify -pl platform-agent -am "-Dit.test=ClosedLoop13StepsIT" "-Dfailsafe.failIfNoSpecifiedTests=false"
```

每步都会打印 `序号:步骤名 [trace-id] 说明`，共 13 行，最后要求 `BUILD SUCCESS`。

### 6. 多租户隔离验收（真实 PostgreSQL）

```powershell
# 启动数据库（本机已有 postgres:16 镜像）
docker run -d --name ontology-pg -e POSTGRES_PASSWORD=postgres `
  -e POSTGRES_DB=ontology -p 55432:5432 postgres:16

# 执行迁移 + RLS + 跨租户矩阵
powershell -ExecutionPolicy Bypass -File .\scripts\verify-tenant-rls.ps1

# 性能对比（索引是否生效）
docker cp .\scripts\tenant-performance-check.sql ontology-pg:/tmp/perf.sql
docker exec ontology-pg psql -U postgres -d ontology -v ON_ERROR_STOP=1 -f /tmp/perf.sql
```

成功标志：

```text
TENANT RLS E2E: ALL ASSERTIONS PASSED
EXIT_CODE=0
TENANT PERFORMANCE CHECK: PASSED
```

> 验收脚本可重复执行：每次运行前会先撤销并重建 `app_user` 角色与授权，
> 因此可以在同一数据库上反复验证，不会因残留授权而失败。

容器可用 `$env:ONTOLOGY_PG_CONTAINER` 覆盖默认名 `ontology-pg`。

### 7. 发布到 GitHub

```powershell
git add -A
git commit -m "..."
git push origin main
```

---

## 四、工程结构

```
ontology-platform/
├── ontology-core/          元模型、加载器、校验器（语义事实来源）
├── platform-model/         Workspace/Tenant 上下文、模型注册与生命周期、多租户隔离
├── platform-integration/   连接器（PostgreSQL/MySQL/REST/CSV）、映射、身份合并
├── platform-runtime/       对象/关系实例、语义查询、图查询、时态数据
├── platform-logic/         规则、指标、状态机、业务逻辑编排
├── platform-context/       9 阶段上下文流水线、权限过滤
├── platform-action/        动作引擎、审批、幂等、REST 执行器
├── platform-agent/         MCP Server、Agent 注册表、SDK（Python/TypeScript）、验收场景
├── platform-security/      RBAC/ABAC/ReBAC、审计链、SSO、租户请求作用域
├── platform-observability/ Trace 传播、业务指标、探针
├── platform-app/           可启动服务：Spring Boot 主类、REST 与 MCP 入口
├── studio-web/             React + Ant Design + React Flow
├── scripts/                E2E 与多租户验收脚本
├── ontology/               示例本体定义（对象类型、动作类型、角色）
└── docs/                   设计文档、ADR、术语表
```

分层依赖单向：`Controller → Service → Repository`，`Entity` 不直接暴露给 `Controller`。

---

## 五、多租户隔离

隔离从 Workspace 一级升级为 Tenant → Workspace 两级（见 `docs/adr/003-multi-tenant-evolution.md`）：

1. **归属**：`Workspace` 带 `tenant_id`，`Tenant` 在其之上。
2. **冗余与回填**：业务表冗余 `tenant_id`，由 `workspace_id → tenant_id` 推导回填（可推导，无需人工对账）。
3. **强制隔离**：PostgreSQL RLS + 事务级 `SET LOCAL app.tenant_id`。

关键性质：

- 应用层漏写租户条件时，RLS 仍返回 0 行（安全失败）。
- 未设置上下文时 `current_setting('app.tenant_id', true)` 为 NULL，`USING` 为假。
- 单租户部署自动使用默认租户，行为与 V1.0 一致。
- 连接只使用 `SET LOCAL`（事务级），不会残留到池化连接的下一请求。

---

## 六、主验证场景（13 步闭环）

入口：`platform-agent/src/test/java/.../acceptance/ClosedLoop13StepsIT.java`

| 步 | 环节 |
|---|---|
| 1 | 任务理解：识别 Customer/Order/Payment/FollowUp |
| 2 | 模型获取：`ontology-v3` |
| 3 | 数据查询：CRM/ERP/财务真实 SQL |
| 4 | 关系遍历：字段映射、身份合并、Customer→Order→Payment |
| 5 | 规则计算：逾期 > 30 且未付 ≥ 10000，或低信用 |
| 6 | 权限过滤：RBAC/ABAC/ReBAC + 字段遮蔽 |
| 7 | 上下文构建：9 阶段 ContextPackage |
| 8 | 动作请求：CreateFollowUp + LimitCredit |
| 9 | 执行校验：规则、权限、上下文、幂等键 |
| 10 | 人工审批：高风险动作 |
| 11 | 外部执行：真实 REST POST |
| 12 | 结果验证：真实 GET 回查 + 状态机迁移 |
| 13 | 防篡改审计链 |

---

## 七、文档

| 文档 | 内容 |
|---|---|
| `docs/ontology-platform-v1-design.md` | V1.0 完整设计 |
| `docs/GLOSSARY.md` | 术语表（同一件事只有一个叫法） |
| `docs/adr/001-reuse-ontology-core.md` | 复用内核 |
| `docs/adr/002-modular-monolith.md` | 模块化单体 |
| `docs/adr/003-multi-tenant-evolution.md` | 多租户演进 |
| `docs/adr/004-embed-ontology-core.md` | 内核内嵌自包含 |

---

## 八、常见问题

| 现象 | 原因与处理 |
|---|---|
| `UnsupportedClassVersionError ... 65.0` | 用 JDK 21 启动：`$env:JAVA_HOME\bin\java.exe -jar ...` |
| `Unable to find a @SpringBootConfiguration` | 可执行包必须用 `classifier=exec`，否则 fat jar 替换主 artifact |
| `npx openspec` 报找不到可执行文件 | 改用全局 `openspec` 命令 |
| `mvn -o` 报依赖缺失 | 去掉 `-o` 先联网构建一次 |
| GitHub `port 443 Timed out` / `Connection was reset` | 网络抖动，重试；`git ls-remote` 可先验证连通性 |
| RLS 验收报 `permission denied for table workspace` | 应用角色需 `GRANT SELECT ON workspace` |
| 迁移重复执行报约束已存在 | 迁移脚本必须 `DROP CONSTRAINT IF EXISTS` 后再 `ADD` |
