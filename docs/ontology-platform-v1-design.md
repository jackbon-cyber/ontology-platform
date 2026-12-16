# 企业级 Ontology Platform · V1.0 详细设计

> 依据：《从 0 到 1 建一套企业级 Ontology 平台》文章正文 + `F:\本体平台从0到1落地图片和流程图` 九张架构图
> 现状基线：`d:\myproject\ontology-core` / `ontology-cli` / `ontology-generator`（Java 21，145 个 Java 文件，30 个测试类）

---

## 一、结论先行：改造还是重建

**都不是。正确做法是「保留内核，重建平台层」。**

现有三个工程构成的不是「一个本体平台」，而是**一个本体编译器**：它把 YAML 形态的本体定义编译、校验、并生成 Spring 代码骨架。
而文章描述的是一套**运行时平台**：建模工作台 + 语义运行时 + 业务逻辑引擎 + 上下文引擎 + Agent 接入 + 治理。

两者重叠的只有最底下一层。所以：

| 层 | 现有资产 | 处置 |
|---|---|---|
| 元模型（Ontology Meta-Model） | `ontology-core` 的 26 个模型类，表达力已超过文章 V1.0 清单 | **保留并演进**，作为全平台唯一语义权威 |
| 模型校验 | `OntologyValidator` + `ReferenceConsistencyValidator` + 隔离检查 | **保留并扩展** |
| 动作执行 | `RuntimeActionEngine`、`InterpretedActionExecutor`，含幂等/前置条件/授权异常 | **保留并扩展**为 Action Engine |
| 代码生成 | `ontology-generator` 的 Spring/OpenAPI/migration/seed 模板 | **保留**，降级为「项目脚手架」能力，不再是平台主线 |
| 数据集成 / 语义映射 | 无（0 命中 Connector、IdentityResolution） | **新建** |
| Studio 前端 | 无（无 package.json、无任何前端代码） | **新建** |
| Semantic Query / Graph Query | 无（0 命中） | **新建** |
| Metric Engine / State Machine 引擎 | 仅有 `Metric` 概念缺失、`LifecycleDef`/`TransitionDef` 有定义无引擎 | **新建引擎，复用定义** |
| Context Engine / MCP / Agent Registry | 无（0 命中） | **新建** |
| 可观测性 / 多租户 / 治理 | 无 | **新建** |

### 为什么不整体重写

`ontology-core` 的元模型已经把文章列出的 V1.0 实体基本覆盖了，而且比文章更细：
`ObjectTypeDef`、`PropertyDef`、`LinkTypeDef`、`ActionTypeDef`、`RuleDef`、`LifecycleDef`、`TransitionDef`、`ConditionDef`、`EffectDef`、`AuthorizationDef`、`RequiredApprovalDef`、`ValueExpr`、`FunctionDef`、`EventDef`、`RoleDef`。
重写等于把这套已经过校验器和测试打磨的语义重新发明一遍，且必然引入语义漂移。

### 为什么不原地改造

现有工程的形态是「CLI + 代码生成器」，没有 HTTP 服务、没有数据库存取层、没有前端、没有运行时。要在里面长出 Studio、Context Engine、MCP，等于把平台层塞进一个为「离线编译」设计的结构里，最终会是两个架构硬拼在一起。

### 分界线的判定标准

> 凡是**描述业务世界是什么**的，进 `ontology-core`；
> 凡是**让这个描述跑起来、查得到、算得出、执行得了**的，进新平台工程。

---

## 二、目标架构

### 2.1 八层视图（对应文章与图片）

```
┌─ AI 应用层 ────────── AI Agent · 智能 Copilot · 企业应用
├─ AI Runtime 层 ────── Context Engine · MCP · Agent Registry · API/SDK
├─ 业务运行层 ───────── 动作引擎 · 规则引擎 · 指标引擎 · 状态机
├─ 本体核心层 ───────── ObjectType · Property/Relationship · BusinessRule
│                        ActionDefinition · 版本管理 · 发布审批 · 影响分析
├─ 数据集成层 ───────── Connector · Data Mapping · Virtual Query · CDC
├─ 基础设施层 ───────── PostgreSQL · 图存储 · 向量存储 · Redis
└─ 治理横切 ─────────── 身份 · 安全管控(RBAC/ABAC/ReBAC) · 操作审计 · 可观测性
```

**安全、治理、可观测是三根贯穿立柱，不是最上面的一个模块。**
每一次对象查询、关系遍历、上下文构建、动作执行都要经过它们，不能只在登录时判一次。

### 2.2 主线收敛

```
Data → Ontology → Business Logic → Context → Agent → Action → Governance
```

任何一条能力若不能落到这条主线上，V1.0 不做。

### 2.3 工程划分

沿用现有 Maven 多模块习惯，新增一个聚合工程 `ontology-platform/`：

```
ontology-platform/
├── ontology-core            （现有，保留：元模型 + 校验 + 动作语义）
├── ontology-cli             （现有，保留）
├── ontology-generator       （现有，保留，降级为脚手架）
├── platform-model           （新）模型仓库：Workspace/Domain/版本/分支/diff/影响分析
├── platform-integration     （新）Connector 框架 + Data Mapping + Identity Resolution
├── platform-runtime         （新）Model Registry + Semantic Query + Graph Query
├── platform-logic           （新）Rule / Metric / StateMachine 引擎
├── platform-context         （新）Context Pipeline
├── platform-action          （新）Action Engine（在 core 的语义上编排）
├── platform-agent           （新）MCP Server + Agent Registry + SDK
├── platform-security        （新）RBAC/ABAC/ReBAC
├── platform-observability   （新）OpenTelemetry + Trace
└── studio-web               （新）React + TypeScript + React Flow
```

**V1.0 是模块化单体，不是微服务。** 早期最大的风险在核心模型与运行机制是否稳，不在服务数量。
一上来拆十几个微服务，时间会花在服务发现、网络调用、分布式事务、部署运维上，这些替代不了本体能力本身。
各模块之间有清晰接口与数据库边界，为将来拆分留余地。

### 2.4 分层依赖（单向）

```
API Layer → Application Layer → Domain Layer → Infrastructure Layer
```

- API：请求接收、参数校验（DTO，不暴露 Entity）
- Application：用例编排
- Domain：核心领域模型与业务规则
- Infrastructure：数据库、缓存、连接器、外部服务

---

## 三、核心元模型

### 3.1 V1.0 实体清单

| 元模型 | 作用 | 现有 `ontology-core` 对应 |
|---|---|---|
| Workspace | 隔离不同项目/组织 | 新增 |
| Domain | 业务领域（销售/供应链/财务） | `Ontology.domain` 已有字段 |
| ObjectType | 业务对象类型（Customer/Order） | `ObjectTypeDef` ✅ |
| Property | 对象属性 | `PropertyDef` ✅ |
| RelationshipType | 对象间关系 | `LinkTypeDef` ✅ |
| BusinessRule | 业务规则 | `RuleDef` ✅ |
| Metric | 业务指标 | 需扩展 |
| ActionDefinition | 业务动作定义 | `ActionTypeDef` ✅ |
| EventDefinition | 业务事件 | `EventDef` ✅ |
| Constraint | 业务约束 | `ConditionDef` 部分 |
| Policy | 安全策略 | `AuthorizationDef` ✅ |
| ObjectInstance | 实际业务对象 | 新增（运行时） |
| RelationshipInstance | 实际业务关系 | 新增（运行时） |
| EventRecord | 事件记录 | `PendingEvent`/`CatalogEvent` 部分 |

**关键区分：`ObjectType` 是类型，`ObjectInstance` 是具体对象。**
`Customer` 是类型，某一家真实客户企业才是一个实例。模型定义与业务数据必须分开管，
否则模型一改、数据一更新，两边互相牵连，后期无法治理。

### 3.2 RelationshipType 需要定义的内容

起点对象类型、目标对象类型、关系名称、关系方向、基数约束、反向关系、
关系属性、数据映射方式、关系访问权限。

这已经超出「把数据库外键换个写法」——它要在业务语义层把关系的名称和含义讲明白，
这样应用和 Agent 才读得懂「客户有哪些订单、订单里有哪些产品、订单对应哪些付款记录」。

### 3.3 Ontology First 原则

所有能力围着同一套元模型建。不能出现：数据集成模块自己维护一套客户定义，
Rule Engine 又维护另一套，Agent 还在 Prompt 里再攒一套。
真那样，平台只是把原来散在各系统的业务逻辑，重新散到了自己的各模块里。

---

## 四、数据集成

### 4.1 不迁移全部数据

本体平台不是新 ERP，也不是新数据仓库。数据留在原系统，平台负责语义映射和统一访问。

```
源系统（CRM/ERP/Finance）
   ↓
语义映射（Connector + Data Mapping + Identity Resolution）
   ↓
统一业务对象（Customer/Order/Product/Payment/Employee）
```

### 4.2 Connector 接口

```java
public interface OntologyConnector {
    void connect();
    void disconnect();
    boolean testConnection();
    List<SchemaDescriptor> discoverSchemas();
    SchemaDescriptor getSchema(String table);
    DataPage readData(String table, ReadOptions options);
    QueryResult executeQuery(String query, Map<String, Object> params);
    ConnectorCapabilities getCapabilities();
    HealthStatus getHealthStatus();
}
```

V1.0 四类实现：PostgreSQL、MySQL、REST API、CSV/Excel Importer。
将来接 Oracle、SQL Server 只需加 Adapter，不动本体核心代码。

### 4.3 Data Mapping

字段级映射必须支持：类型转换、枚举转换、默认值、数据清洗、主键识别、转换规则。

```
crm_customer.name        → Customer.customer_name
crm_customer.region      → Customer.region
erp_customer.credit_level→ Customer.credit_level
ar_receivable.amount     → Payment.amount
```

### 4.4 Identity Resolution（最容易被忽略、也最致命）

CRM 的 `customer_id` 和 ERP 的 `customer_code` 可能对不上。
只把字段连起来而没有稳定的身份识别机制，就会出现：同一个客户被拆成两个对象，或两个不同客户被错误合并。

设计：
- 每个对象有**平台内部稳定标识**（ULID，已有 `UlidTemplate`）
- 维护 `ExternalIdentityMap(internal_id, system, external_id, confidence)`
- 匹配策略可组合：精确主键 → 规范化字段（如统一社会信用代码）→ 规则匹配 → 人工确认队列
- **合并必须可回溯、可拆分**（保留合并前后的映射链）

### 4.5 三种运行模式

| 模式 | 工作方式 | 适用 |
|---|---|---|
| Virtual Query | 直接查外部系统 | 实时性要求高 |
| Scheduled Sync | 按周期同步 | 更新频率低 |
| CDC / Event | 依变更或事件更新 | 对变化响应要求高 |

V1.0 先做数据库直连 + 基础同步 + 映射测试，CDC 与事件机制往后放。

### 4.6 Data Profiling 与 Data Quality

必须能查：主键是否存在、字段类型是否匹配、空值、重复、枚举合法性、映射成功率、同步异常。
否则平台只能证明「连上了数据源」，证明不了「数据能可靠地跑业务」。

---

## 五、Ontology Studio

三栏式：

```
左栏 模型导航树         中栏 可视化建模        右栏 属性配置
Workspace/Domain       Customer → Order       ObjectType/Properties
ObjectType/Properties  Customer → Employee    Relations/Rules/Permissions

底部：校验 | 错误 | 模型变更 | 发布
```

前端 React + TypeScript，图形建模用 React Flow，组件库 Ant Design。

### 5.1 Model Validator 检查项

- 对象定义是否完整
- 属性类型是否正确
- 主键与唯一性配置是否合理
- 关系两端是否存在
- 关系基数是否符合定义
- 数据映射是否有效
- 规则引用是否存在
- Action 依赖是否完整
- 权限策略是否有效

现有 `OntologyValidator` 覆盖了其中一部分（引用一致性、隔离检查），需要补齐数据映射与权限两类。

### 5.2 模型生命周期（模型与运行时必须分离）

```
DRAFT → VALIDATING → VALIDATED → PENDING_APPROVAL → APPROVED → PUBLISHED → RUNTIME
```

每次发布生成独立版本并记录变更内容；新版本出问题必须能回滚到之前的稳定版本。
设计人员改模型不应影响正在跑的 Agent 与业务应用。

---

## 六、Ontology Runtime

### 6.1 Model Registry

模型加载、版本查询、依赖管理、结构校验、发布记录、回滚、运行时缓存。
**运行时不能随便读一个草稿模型**，必须加载已发布且校验过的版本。
发布后执行缓存失效或版本切换，保证运行时模型一致性。

### 6.2 Semantic Query

统一 DSL，应用不依赖底层表结构：

```json
{
  "objectType": "Customer",
  "filter": { "region": { "eq": "华东" } },
  "relationships": [
    { "name": "orders", "filter": { "payment_status": { "eq": "UNPAID" } } }
  ],
  "limit": 100
}
```

执行链路：解析 DSL → 加载模型 → 校验对象与属性 → 校验关系有效性 → 权限判断 →
生成底层查询计划 → 访问真实数据源 → 组装业务对象 → 返回结构化结果。

**禁止把 DSL 直接拼成一条 SQL 字符串。** 否则一个方便的语义查询接口就变成绕过数据库安全机制的口子。

### 6.3 Graph Query

V1.0 支持：一跳、多跳、反向关系、子图查询、路径查询，外加查询深度限制与结果数量限制。

**不引入通用图计算系统。** 若主要业务关系用 PostgreSQL 递归 CTE 就能查出来，就先建查询引擎，
再看实际数据规模与复杂度决定是否上独立图存储。技术架构由业务查询需求定，不被名词牵着走。

---

## 七、业务逻辑引擎

### 7.1 Rule Engine

```
Rule: CustomerHighRisk
IF  overdue_days > 30 AND unpaid_amount > 0
THEN risk_level = HIGH
```

规则必须有明确的输入/输出 Schema。V1.0 支持：基础表达式、AND/OR、比较、条件判断、
数值计算、对象属性引用、规则优先级、规则版本、模拟测试、执行日志。

**第一版不允许任意脚本执行。** 规则引擎先要可控、可测试、可追踪。

### 7.2 Metric Engine

```
Customer Unpaid Amount = SUM(Unpaid Order Amount)
```

支持公式、聚合方式、维度、过滤条件、单位、精度。
V1.0 聚合：SUM、COUNT、AVG、MIN、MAX、DISTINCT_COUNT + 基础公式。
这样多个应用与 Agent 共用同一套指标定义，消除口径不一致。

### 7.3 State Machine

```
Order: CREATED → PENDING_PAYMENT → PAID → PROCESSING → SHIPPED → COMPLETED
```

每次状态变化检查：当前状态、目标状态、转换规则、用户权限、业务条件。
现有 `LifecycleDef`/`TransitionDef` 已有定义，缺引擎。

三者合起来即 Business Logic Engine。

---

## 八、Action Engine

### 8.1 Action 是元模型的一等对象

一个完整 `ActionDefinition` 包含：目标对象、输入 Schema、输出 Schema、前置条件、
规则绑定、权限策略、审批策略、执行器、超时、重试策略、幂等机制。

```yaml
Action: CreateFollowUp
Target: Customer
Input: [customer_id, task_title, reason, owner, due_date]
Preconditions: [Customer exists, Customer is active]
Permission: User can create follow-up task
Executor: CRM REST API
```

### 8.2 执行链路

```
Agent/Application → Action API → Input Validation → Object Resolution
→ Precondition Check → Business Rule Evaluation → Permission Check
→ Risk Assessment → Human Approval → Executor → Result Verification → Audit & Trace
```

现有 `RuntimeActionEngine` 已覆盖 Input Validation、Precondition、Authorization、Idempotency 的核心，
缺 Risk Assessment、Human Approval、Result Verification、Audit 四段编排。

### 8.3 失败与重复执行必须提前考虑

外部接口不可靠：可能超时、报错；也可能 CRM 已经建好了任务但响应丢了；
或 Agent 把同一请求提交了两次；或执行到一半对象状态变了。

必须支持：执行状态、幂等键、超时、重试、失败原因、结果验证、补偿机制。

**不能把 HTTP 200 当业务成功**，要确认预期的业务结果是否真的发生。
企业级 Action Execution 与普通工具调用的差距就在这里。

---

## 九、Context Engine

### 9.1 不能把所有数据塞进 Prompt

企业任务常牵涉多个对象、多个关系、多条规则。若每个 Agent 都自己满世界找信息，
一来重复建设，二来容易遗漏，三来容易不一致。

### 9.2 Context Pipeline

```
Task Input → Task Analysis → Context Planning → Schema Retrieval
→ Object Retrieval → Graph Retrieval → Rule Retrieval
→ Permission Filtering → Evidence Assembly → Context Package
```

- Task Analysis：识别任务目标与涉及的业务领域
- Context Planning：定下需要哪些对象、关系、规则
- Schema Retrieval：拿相关对象的结构定义
- Object Retrieval：查实际业务对象
- Graph Retrieval：沿本体关系取相关数据
- Rule Retrieval：拿任务要用的规则与指标
- Permission Filtering：按当前用户与 Agent 身份过滤
- Evidence Assembly：把数据来源、规则、证据组织到一起

### 9.3 Context Package 必须可追溯

```json
{
  "task_id": "task-001",
  "model_version": "1.0.0",
  "objects": [], "relationships": [], "rules": [], "metrics": [],
  "evidence": [], "security_context": {},
  "generated_at": "2026-12-15T00:00:00Z"
}
```

出错时能顺着证据往回追。

**权限过滤必须发生在 Context 构建过程中**，而不是把所有数据一股脑交给 Agent 再指望它自己守规矩。
权限控制由平台执行。

---

## 十、MCP 与 SDK

### 10.1 标准 Agent Tools

```
get_object_schema     get_object           search_objects
get_relationships     query_subgraph       evaluate_rule
calculate_metric      get_business_context list_actions
execute_action        get_execution_status get_evidence
```

### 10.2 MCP 层只管协议适配

**不要在 MCP Server 里重新实现一套业务逻辑。**
MCP 只负责协议适配、工具注册、参数转换、结果返回。

```
MCP Request → Authentication → Agent Identity → Permission Check
→ Ontology Service → Business Runtime → MCP Response
```

这样 REST、MCP、SDK 最后调的都是同一套业务能力。

### 10.3 Agent Registry

记录 Agent 身份、所属 Workspace、能访问哪些对象、能执行哪些 Action、权限策略。
**Agent 不该默认就有管理员权限。**

---

## 十一、治理

### 11.1 Security 三层

| 层 | 管什么 | 例子 |
|---|---|---|
| RBAC | 角色权限 | 管理员、销售、财务、运营 |
| ABAC | 属性权限 | 只能看所属区域的客户、特定敏感级别数据 |
| ReBAC | 关系权限 | 客户经理只能访问自己负责的客户 |

粒度覆盖：Workspace、Domain、ObjectType、ObjectInstance、Property、Relationship、Action。

### 11.2 Governance（模型变更可控）

Model Version、Model Branch、Model Diff、Dependency Check、Impact Analysis、Publish Management、Rollback。

改 Customer 一个字段可能牵动十几个 Agent 与业务应用，发布前就要识别依赖与潜在影响。

### 11.3 Observability

统一 Trace ID 串联 API、Runtime、Rule Engine、Context Engine、Action Engine 及外部系统。
OpenTelemetry 作底座。

企业级可观测性不能只盯 CPU/内存/接口耗时，它得能还原一项业务任务从头到尾的执行过程：
谁发起、哪个 Agent、哪个模型版本、查了哪些对象、用了哪条规则、过没过权限、走没走审批、
外部接口成功没有、业务结果验没验过。

---

## 十二、技术栈（V1.0）

| 领域 | 方案 |
|---|---|
| 前端 | React + TypeScript + Ant Design + React Flow |
| 后端 | Java 21（沿用现有工程，不引入第二语言） |
| API | REST + OpenAPI |
| 元数据 | PostgreSQL |
| 对象/关系实例 | PostgreSQL / 外部数据源 |
| 向量 | pgvector（按需） |
| 缓存 | Redis（按需） |
| Agent 接入 | MCP |
| 可观测 | OpenTelemetry |
| 部署 | Docker Compose |

**PostgreSQL 是核心存储，但不代表所有业务数据都得进 PostgreSQL。**
Redis、pgvector 按实际功能需求逐步引入，不为了让架构图好看就全部署上。

---

## 十三、研发路线

| 阶段 | 内容 | 验收标准 |
|---|---|---|
| **Phase 1 Ontology Core** | Workspace、Domain、ObjectType、Property、Relationship、Graph Designer、DataSource、DataMapping、Object Runtime、Relationship Query、Model Version、基础权限 | 能连真实数据库，定义 Customer/Order/Product，把真实数据映射成业务对象，完成对象与关系查询 |
| **Phase 2 Business Runtime** | Rule/Metric/StateMachine Engine、Action Registry、Action Designer、REST Executor、Permission Guard、Approval Workflow、Execution Audit | 能基于本体对象执行真实业务规则，并通过 Action Engine 安全调用外部业务系统 |
| **Phase 3 AI Runtime** | Context Engine、Graph Retrieval、Context Builder、MCP Server、Agent Registry、Agent Permission、Python/TS SDK、Agent Trace | 外部 Agent 能通过 MCP/API 查对象、遍历关系、算规则、拿上下文，再调用被授权的动作 |
| **Phase 4 Enterprise Governance** | 完整 ABAC/ReBAC、Model Branch/Diff、Impact Analysis、Advanced Audit、Temporal Data、多租户增强、企业 SSO、高可用 | 具备完整模型治理、权限管理、变更追踪、生产运维能力 |

依赖关系：`Ontology Core → Business Runtime → AI Runtime → Enterprise Governance`。
先把对象和关系建准，再把规则和动作跑通，最后才让 AI 进到业务运行环境里。

---

## 十四、最终验收

**别数页面，看能不能办成一件真事。**

场景：「找出华东地区逾期超过 30 天的高风险客户，分析他们的未付款订单，再给符合条件的客户建跟进任务。」

| # | 步骤 | 责任模块 |
|---|---|---|
| 1 | 任务理解：识别牵涉 Customer、Order、Payment | Agent |
| 2 | 模型获取：拿到对象定义与关系定义 | Ontology Runtime |
| 3 | 数据查询：从 CRM/ERP/财务取真实数据 | Data Mapping |
| 4 | 关系遍历：客户→订单→付款 | Graph Query |
| 5 | 规则计算：逾期天数、未付款金额、风险等级 | Rule Engine |
| 6 | 权限过滤：能否访问这些客户/订单/敏感字段 | Security |
| 7 | 上下文构建：组织成结构化上下文 | Context Engine |
| 8 | 动作请求：提交 CreateFollowUp | Agent |
| 9 | 执行校验：参数、对象状态、前置条件、规则、权限 | Action Engine |
| 10 | 人工审批：命中审批策略则进审批 | Approval Workflow |
| 11 | 外部执行：调 CRM 建跟进任务 | Executor |
| 12 | 结果验证：确认 CRM 真的建出来了，拿到任务 ID | Result Verification |
| 13 | 审计追踪：记全链路 | Audit & Trace |

这条线能在真实数据与真实业务系统上稳定跑起来，平台才算真的具备从业务语义到 AI 业务执行的底子。

---

## 十五、变更影响声明（针对现有 ontology 工程）

| 维度 | 影响 |
|---|---|
| 影响的已有类 | `ontology-core` 的 `Ontology`、`OntologyValidator`、`RuntimeActionEngine` 需扩展字段与校验项 |
| 向后兼容 | 元模型**只增不改**：新增字段一律可选并给默认值，保证既有 YAML 定义与生成器模板继续可用 |
| 调用方配合 | `ontology-generator` 的模板需同步支持新增元模型字段；`ontology-cli` 需新增 `platform` 子命令组 |
| 新旧共存 | 可以。`ontology-cli`/`generator` 保持原状作为「项目脚手架」，新平台独立工程运行，两者共享同一 `ontology-core` 版本 |
| 风险 | `ontology-core` 被两侧共用，任何破坏性改动都会同时影响脚手架与新平台 → 元模型变更必须走版本号 + 兼容性检查 |

---

## 十六、V1.0 若只能挑三个能力

**本体元模型、数据语义映射、Ontology Runtime。**

只有先把业务对象定义准，把真实数据映射进来，把对象关系查询跑通，
后面的规则、Context、Agent、Action 才有可靠的运行基础。
