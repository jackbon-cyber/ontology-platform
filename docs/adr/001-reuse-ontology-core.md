# ADR-001 · 保留 ontology-core 内核，重建平台层

- 状态：已接受
- 日期：2026-12-16

## 背景

`d:\myproject` 下已有三个 Java 21 工程：`ontology-core`（83 个 Java 文件）、`ontology-cli`（5）、`ontology-generator`（57），共 30 个测试类。
对它们做能力扫描的结果是：`ContextEngine`、`Mcp`、`GraphQuery`、`SemanticQuery`、`Connector`、`IdentityResolution`、`MetricEngine`、`StateMachine`、`RuleEngine`、`pgvector`、`JdbcTemplate` 全部 **0 命中**，也没有任何前端代码。

也就是说，现有代码不是「一个本体平台」，而是**一个本体编译器**：读 YAML → 校验 → 生成 Spring 代码骨架。

而目标是一套运行时平台（建模工作台 + 语义运行时 + 业务逻辑 + 上下文引擎 + Agent 接入 + 治理）。

## 可选方案

| 方案 | 做法 | 代价 |
|---|---|---|
| A 完全重写 | 新建一切，旧工程不动 | 26 个已打磨的元模型类、校验器、动作语义全部重造，必然语义漂移 |
| B 原地改造 | 在现有三工程里长出全部平台能力 | 为「离线编译」设计的结构里硬塞 Studio/MCP/Context，最终两套架构硬拼 |
| C 保留内核重建平台层 | `ontology-core` 作唯一语义权威，新建 `platform-*` 模块与前端 | 需要管理共享内核的版本兼容 |

## 决定

**选 C。**

分界线只有一条：

> 凡是**描述业务世界是什么**的 → `ontology-core`；
> 凡是**让描述跑起来、查得到、算得出、执行得了**的 → 新平台工程。

## 理由

- `ontology-core` 的元模型（`ObjectTypeDef`、`LinkTypeDef`、`ActionTypeDef`、`RuleDef`、`LifecycleDef`、`TransitionDef`、`AuthorizationDef`、`RequiredApprovalDef`、`ValueExpr` …）已经把文章列出的 V1.0 实体基本覆盖，且比文章更细。
- 已有 `OntologyValidator`、`ReferenceConsistencyValidator`、隔离检查，是可复用的资产。
- `RuntimeActionEngine` / `InterpretedActionExecutor` 已具备幂等、前置条件、授权异常的处理骨架。
- 而平台层（查询、上下文、Agent、前端、连接器）在现有工程中完全不存在，属于纯新增，塞进旧结构没有收益。

## 后果

- `ontology-core` 被脚手架与新平台两侧共用 → 任何破坏性改动都会同时影响两边。因此元模型**只增不改**：新字段一律可选并带默认值，变更须走版本号 + 兼容性检查。
- `ontology-generator` 降级为「项目脚手架」能力，不再是平台主线。
- 新平台独立工程、独立发布节奏。

## 放弃的方案与原因

- **A 完全重写**：丢掉已验证的元模型与校验器，重造一遍还会引入与旧 YAML 定义的不兼容。
- **B 原地改造**：架构形态不匹配（编译器 vs 运行时），长期会形成两套并存的结构。
