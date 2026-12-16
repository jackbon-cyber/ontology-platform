# Proposal · 企业级 Ontology Platform V1.0

## Why

企业里 `CRM`、`ERP`、`MES`、`WMS`、财务各跑各的，客户、订单、产品、库存、合同、付款分散在不同系统，
每套系统有自己的数据结构、业务定义和接口规范。平时相安无事，一旦要交给 AI Agent 干活就立刻暴露：

> 「找出华东地区逾期超过 30 天的高风险客户，分析这些客户的未付款订单，再给符合条件的客户建跟进任务。」

这件事压着五件事：**数据集成、业务语义、规则计算、权限控制、系统执行**。
光靠 RAG、Prompt 或 Function Calling 扛不下来。企业缺的是一层夹在数据系统、业务应用与 AI Agent 之间的**业务基础设施**。

现有的 `ontology-core` / `ontology-cli` / `ontology-generator` 只解决了其中很小的一段：
它们能把本体定义编译成代码骨架，但没有运行时、没有查询层、没有前端、没有上下文引擎、没有 Agent 接入。
换句话说，**现在有编译器，没有平台**。

## What Changes

新增一个聚合工程 `ontology-platform/`，在保留 `ontology-core` 作为唯一语义权威的前提下，补齐运行时平台：

- **Platform Model**：Workspace / Domain / 模型版本 / 分支 / Diff / 影响分析
- **Data Integration**：Connector 框架（PostgreSQL、MySQL、REST、CSV-Excel）+ Data Mapping + Identity Resolution
- **Ontology Runtime**：Model Registry + Semantic Query DSL + Graph Query
- **Business Logic**：Rule Engine、Metric Engine、State Machine
- **Action Engine**：在现有动作语义之上补齐风险评级、人工审批、结果验证、审计
- **Context Engine**：九段式 Context Pipeline，产出可追溯的 Context Package
- **Agent Integration**：MCP Server、Agent Registry、Python/TS SDK、CLI
- **Security**：RBAC / ABAC / ReBAC 三层，覆盖对象、属性、关系、动作
- **Governance & Observability**：模型治理 + OpenTelemetry 全链路追踪
- **Studio**：React + TypeScript + React Flow 建模工作台

## Non-goals

V1.0 明确不做：

1. **不做知识图谱管理工具。** 平台不是「实体管理页 + 图谱可视化」，它要承载规则、指标、状态、权限与动作。
2. **不替换 CRM / ERP / MES。** 不要求企业把数据迁到新库；数据留在原系统，平台只做语义映射与统一访问。
3. **不引入通用图计算系统。** 先用 PostgreSQL 递归查询验证，由实际数据规模决定是否上独立图存储。
4. **不拆微服务。** V1.0 是模块化单体。
5. **不实现多租户。** 只做 Workspace 级隔离，并预留演进路径（ADR-003）。
6. **不允许 Rule Engine 执行任意脚本。** 规则必须可控、可测试、可追踪。
7. **不在 MCP Server 里重写业务逻辑。** MCP 只做协议适配。
8. **不把 Semantic Query DSL 直接拼成 SQL 字符串。**

## Impact

| 区域 | 影响 |
|---|---|
| `ontology-core` | 元模型**只增不改**（新增字段一律可选并带默认值）；`Metric` 概念需扩展 |
| `ontology-generator` | 模板需同步支持新增元模型字段；定位降级为「项目脚手架」 |
| `ontology-cli` | 新增 `platform` 子命令组 |
| `openspec` 主规格 | 新增 10 个能力规格；`ontology-model` / `ontology-codegen` 不变（编译期 vs 运行期不重叠） |
| 新工程 | `ontology-platform/`（Java 21 多模块）+ `studio-web`（React/TS） |

## 验收总纲

不看建了多少 ObjectType、写了多少 API、画了多少图，只看一件事：

> 能否在真实数据与真实业务系统上，完整跑通一件跨系统的企业业务任务（13 步闭环）。

这条线跑通，平台才算具备从业务语义到 AI 业务执行的底子。
