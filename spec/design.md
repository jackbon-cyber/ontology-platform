# Design · 企业级 Ontology Platform V1.0

## Context

现有 `ontology-core` / `ontology-cli` / `ontology-generator` 是一个**本体编译器**（YAML → 校验 → 生成 Spring 代码），
而目标是一套**运行时平台**。本变更在保留 `ontology-core` 作为唯一语义权威的前提下，新建 `ontology-platform/` 聚合工程。

多租户问题已决策：V1.0 只做 Workspace 级隔离，每行带 `workspace_id`，演进路径见 ADR-003。

## 工程结构

```
ontology-platform/
├── ontology-core            （现有，保留：元模型 + 校验 + 动作语义）
├── ontology-cli             （现有，保留；新增 platform 子命令组）
├── ontology-generator       （现有，降级为项目脚手架）
├── platform-model           Workspace/Domain/版本/分支/diff/影响分析
├── platform-integration     Connector + Data Mapping + Identity Resolution
├── platform-runtime         Model Registry + Semantic Query + Graph Query
├── platform-logic           Rule / Metric / StateMachine
├── platform-context         Context Pipeline
├── platform-action          Action Engine 编排（风险、审批、验证、审计）
├── platform-agent           MCP Server + Agent Registry + SDK
├── platform-security        RBAC / ABAC / ReBAC
├── platform-observability   OpenTelemetry + Trace
└── studio-web               React + TypeScript + React Flow
```

**模块化单体**（ADR-002）。模块间只通过接口调用，禁止跨模块直接访问对方数据表。

## 分层

```
API Layer → Application Layer → Domain Layer → Infrastructure Layer
```

- **API**：请求接收、DTO 参数校验（Entity 不出 Controller）
- **Application**：用例编排
- **Domain**：核心领域模型与业务规则
- **Infrastructure**：数据库、缓存、连接器、外部服务

## 元模型演进策略

`ontology-core` 被脚手架与新平台两侧共用，因此：

- 元模型**只增不改**：新字段一律可选并带默认值
- 破坏性变更必须升主版本号并附兼容性检查
- `Metric` 概念需要扩展（现有模型缺指标定义）
- 现有 `LifecycleDef` / `TransitionDef` 已有定义但缺引擎，引擎放在 `platform-logic`

## 关键设计决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他 |
|---|---|---|---|---|
| 存储 | 专用图库 / PostgreSQL | PostgreSQL + 递归查询 | 已有数据规模可用；运维简单 | 图库在 V1.0 规模下是过度设计 |
| 数据集成 | 全量迁移 / 语义映射 | 语义映射 | 平台不是新数仓 | 迁移成本高且与「不替换原系统」冲突 |
| 服务形态 | 微服务 / 模块化单体 | 模块化单体 | 早期风险在模型而非服务数 | 微服务把复杂度前移 |
| 隔离 | 无 / Workspace / 多租户 | Workspace + 预留 Tenant | 成本前置易返工 | 见 ADR-003 |
| 规则执行 | 脚本 / 受限表达式 | 受限表达式 | 可控、可测试、可追踪 | 脚本无法静态校验 |
| MCP | 独立实现 / 协议适配 | 协议适配 | 避免第二份业务逻辑 | 独立实现必然漂移 |
| 内核 | 重写 / 复用 | 复用 | 26 个元模型类已验证 | 重写必然语义漂移，见 ADR-001 |

## 数据流（主线）

```
Data → Ontology → Business Logic → Context → Agent → Action → Governance
```

## 风险与缓解

| 风险 | 缓解 |
|---|---|
| 共享内核被两侧改动破坏 | 元模型只增不改 + 版本号 + 兼容性检查 + 两侧各自的回归测试 |
| 语义查询成为绕过安全的缺口 | DSL 必须经过解析、类型校验、权限过滤与成本控制，禁止字符串拼 SQL；架构测试断言 |
| 上下文泄露越权数据 | 权限过滤在 Context 构建中执行；Context Package 记录 security_context |
| 动作重复执行 | 幂等键 + 结果验证 + 回查 |
| 多租户返工 | 每行 `workspace_id` + 仓储强制过滤 + 唯一性约束带前缀 |

## 迁移计划

1. **Phase 1**：`platform-model` + `platform-integration` + `platform-runtime`（Ontology Core）
2. **Phase 2**：`platform-logic` + `platform-action`（Business Runtime）
3. **Phase 3**：`platform-context` + `platform-agent`（AI Runtime）
4. **Phase 4**：`platform-security` 完整化 + `platform-observability` + 多租户预留（Enterprise Governance）

每阶段以其验收标准为准，不通过不进入下一阶段。

## Open Questions

1. 图存储的切分阈值需要实测数据（查询延迟 vs 数据量）后再定。
2. Identity Resolution 的自动匹配阈值与人工确认比例，需要真实数据样本校准。
3. Studio 是否需要 V1.0 就支持多人协同编辑（乐观锁 / 分支），或先单用户草稿。
