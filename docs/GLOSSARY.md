# 术语表 · 企业级 Ontology Platform

> 本项目里同一件事只能有一个叫法。跨角色叫法不一致的，以本表为准。

## 本体层

| 术语 | 一句话定义 |
|---|---|
| **Ontology** | 一套描述企业业务世界的元模型快照：有哪些对象类型、关系、规则、指标、动作。 |
| **ObjectType** | 业务对象的*类型*，如 `Customer`、`Order`。是定义，不是数据。 |
| **ObjectInstance** | 某个 `ObjectType` 的*具体*对象，如「杭州某某科技有限公司」这个客户。 |
| **Property** | 对象或关系上的字段定义，如 `customer_name`、`amount`。 |
| **RelationshipType** | 两个 `ObjectType` 之间关系的*类型*，含起点、终点、基数、反向关系、访问权限。 |
| **RelationshipInstance** | 两个 `ObjectInstance` 之间实际存在的一条关系。 |
| **BusinessRule** | 有明确输入/输出 Schema 的业务判断，如「逾期 > 30 天且未付款 > 0 ⇒ 高风险」。 |
| **Metric** | 有统一口径的业务指标计算式，如 `Customer Unpaid Amount = SUM(Unpaid Order Amount)`。 |
| **ActionDefinition** | 一个可在业务对象上执行的受控操作的完整定义（输入、前置条件、权限、审批、执行器、幂等）。 |
| **EventDefinition** | 可发生并需被记录的业务事件类型。 |
| **Constraint** | 对模型或实例的约束条件（唯一性、必填、范围等）。 |
| **Policy** | 安全策略的声明式定义，由 Security 层解释执行。 |

## 平台层

| 术语 | 一句话定义 |
|---|---|
| **Workspace** | 最外层隔离单元。一个项目或组织一个 Workspace，所有模型与数据都归属某个 Workspace。 |
| **Domain** | Workspace 内的业务领域划分，如销售、供应链、财务。 |
| **Model Registry** | 运行时唯一可信的模型来源：只管已发布、已校验的版本，可回滚。 |
| **Model Version** | 一次发布产生的不可变模型快照。运行时加载的是版本，不是「当前草稿」。 |
| **Semantic Query** | 用业务对象和属性表达的查询 DSL，不依赖底层库表结构。 |
| **Graph Query** | 沿 `RelationshipType` 做一跳/多跳/反向/子图/路径查询。 |
| **Context Engine** | 为某个任务组装结构化业务上下文的流水线。 |
| **Context Package** | Context Engine 的产物：对象、关系、规则、指标、证据、安全上下文，带模型版本与生成时间。 |
| **Agent Registry** | Agent 身份与权限的登记处。Agent 不默认拥有管理员权限。 |
| **Action Engine** | 把「Agent 想做的动作」变成「受控、可验证、可审计的真实业务操作」的编排层。 |
| **Connector** | 统一的数据源接入适配器（PostgreSQL / MySQL / REST / CSV-Excel）。 |
| **Data Mapping** | 源系统字段到本体属性的语义映射，含类型/枚举/清洗/默认值转换。 |
| **Identity Resolution** | 判定「不同系统里的哪两条记录是同一个人/物」的机制。 |
| **Platform Identity** | 平台内部为每个对象分配的稳定标识（ULID），与外部系统 ID 解耦。 |
| **Evidence** | 支撑某个结论的数据来源、规则与中间结果，用于事后追溯。 |

## 运行时

| 术语 | 一句话定义 |
|---|---|
| **Draft** | 模型编辑态。可随意改，不被运行时读取。 |
| **Published** | 通过校验与审批、可被运行时加载的状态。 |
| **Trace ID** | 串联一次业务任务在 API、Runtime、Rule、Context、Action 与外部系统间全部执行记录的标识。 |
| **Idempotency Key** | 保证同一请求重复提交只生效一次的键。 |
| **Compensation** | 已执行步骤在后续失败时的反向撤销操作。 |

## 容易混淆的三对（必须分开）

1. **ObjectType vs ObjectInstance**：一个是定义，一个是数据。混在一起，模型一改就牵连业务数据。
2. **Model vs Runtime**：设计态与运行态。改模型不应影响正在跑的 Agent。
3. **Workspace vs Tenant**：V1.0 只有 Workspace。将来 Tenant 是 Workspace 之上的一层，见 `docs/adr/003-multi-tenant-evolution.md`。
