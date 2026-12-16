# Tasks · 企业级 Ontology Platform V1.0

> 任务卡标准：每卡必须有**交付物**、**可执行验收断言**、**依赖**。
> 无依赖的卡才允许并行。`- [x]` 只在行为完全实现后勾选。

---

## Phase 0 · 工程底座

- [x] 0.1 建立聚合工程与模块骨架
  - **交付物**：`ontology-platform/pom.xml`（聚合）+ 各 `platform-*` 子模块 `pom.xml`，依赖 `ontology-core`
  - **验收**：`mvn -f ontology-platform/pom.xml -q compile` 成功；`mvn dependency:tree` 中无循环依赖；架构测试断言 `platform-*` 之间不存在跨模块直接引用对方 DAO
  - **依赖**：无
  - **对应规格**：`ontology-platform-model` · design.md

- [x] 0.2 Workspace 隔离底座
  - **交付物**：`WorkspaceContext`（请求级）、`BaseRepository`（强制注入 `workspace_id`）、架构测试
  - **验收**：写一个故意不带 `workspace_id` 的查询，架构测试必须失败；正常查询自动带过滤，集成测试证明 Workspace A 读不到 B 的数据
  - **依赖**：0.1
  - **对应规格**：`ontology-platform-model`「Workspace 是最外层隔离单元」「仓储层强制过滤」

- [ ] 0.2b 多租户预留检查
  - **交付物**：架构测试 + 检查清单，确保所有新表带 `workspace_id`、唯一约束以 `(workspace_id, ...)` 开头、缓存键与异步载荷携带 `workspace_id`
  - **验收**：新增一张不带 `workspace_id` 的表时测试失败
  - **依赖**：0.2
  - **对应规格**：ADR-003

- [ ] 0.3 OpenTelemetry 追踪底座
  - **交付物**：Trace 上下文传播（API → Runtime → Logic → Action → 外部调用）、统一 Trace ID
  - **验收**：一次请求的所有日志共享同一 Trace ID；外部 HTTP 调用自动创建子 span
  - **依赖**：0.1
  - **对应规格**：`ontology-platform-governance`「统一 Trace ID 串联全链路」

---

## Phase 1 · Ontology Core

- [ ] 1.1 元模型扩展（Metric）
  - **交付物**：`ontology-core` 新增 `MetricDef`（公式、聚合、维度、过滤、单位、精度），全部字段可选带默认值
  - **验收**：既有 `ontology.yaml` 无需修改即可加载；`OntologyValidator` 对 Metric 引用不存在的属性报错并定位行号
  - **依赖**：0.1
  - **对应规格**：`ontology-platform-model`「元模型覆盖 V1.0 核心实体」

- [ ] 1.2 模型仓库与版本管理
  - **交付物**：`platform-model` 的模型持久化、不可变版本快照、Model Registry 读取接口
  - **验收**：发布两次生成两个版本，旧版本内容不可被改写；运行时只能读到 `PUBLISHED`
  - **依赖**：0.2、1.1
  - **对应规格**：`ontology-platform-model`「模型版本不可变且可回滚」「草稿不可被运行时读取」

- [ ] 1.3 模型生命周期状态机
  - **交付物**：`DRAFT → VALIDATING → VALIDATED → PENDING_APPROVAL → APPROVED → PUBLISHED → RUNTIME`
  - **验收**：`DRAFT` 直接到 `PUBLISHED` 被拒绝；每次状态转换写入审计
  - **依赖**：1.2
  - **对应规格**：`ontology-platform-model`「模型生命周期状态机」

- [ ] 1.4 Model Diff 与影响分析
  - **交付物**：版本间差异计算、依赖图、影响清单（Agent/Action/Rule/Mapping）
  - **验收**：修改 `Customer.credit_level` 类型后，影响分析列出所有引用方并标注兼容性判定
  - **依赖**：1.2
  - **对应规格**：`ontology-platform-model`「模型分支、差异与影响分析」

- [ ] 1.5 Connector 接口与 PostgreSQL/MySQL 实现
  - **交付物**：`OntologyConnector` 接口 + PG/MySQL 实现 + 注册机制
  - **验收**：`testConnection` 对可用库返回版本信息、对不可用库返回可定位原因；新增连接器不需修改 `ontology-core`
  - **依赖**：0.1
  - **对应规格**：`ontology-platform-integration`「Connector 遵守统一接口」「V1.0 支持四类连接器」

- [ ] 1.6 REST 与 CSV/Excel 连接器
  - **交付物**：REST API Connector、CSV/Excel Importer
  - **验收**：四类连接器的参数化测试全部通过；REST 分页、鉴权、超时可配置
  - **依赖**：1.5
  - **对应规格**：`ontology-platform-integration`「V1.0 支持四类连接器」

- [ ] 1.7 Data Mapping 与类型转换
  - **交付物**：字段级映射（类型、枚举、默认值、清洗、主键、自定义规则）
  - **验收**：`'1'/'0' → PAID/UNPAID` 转换正确；无法识别的值记为映射错误而非丢弃；默认值使用时在证据中标注
  - **依赖**：1.5
  - **对应规格**：`ontology-platform-integration`「Data Mapping 支持完整字段级转换」

- [ ] 1.8 Identity Resolution
  - **交付物**：平台内部 ULID 标识、`ExternalIdentityMap`、可组合匹配策略、人工确认队列、合并/拆分
  - **验收**：`CRM.customer_id=C001` 与 `ERP.customer_code=KH-2024-001` 归并为同一实例；相似但不同客户进入确认队列；误合并可拆分且映射链保留
  - **依赖**：1.7
  - **对应规格**：`ontology-platform-integration`「Identity Resolution 解决跨系统同一实体识别」

- [ ] 1.9 Data Profiling 与 Data Quality
  - **交付物**：主键、类型、空值、重复、枚举合法性、映射成功率、同步异常检查
  - **验收**：对一份含脏数据的数据集，剖析报告准确指出各问题的字段与样例
  - **依赖**：1.7
  - **对应规格**：`ontology-platform-integration`「Data Profiling 与 Data Quality 必须可查」

- [ ] 1.10 Object / Relationship Runtime 与持久化
  - **交付物**：实例存储（独立于模型）、实例的增删改查、关系实例
  - **验收**：给 `Customer` 加可选属性后旧实例仍可读、新属性为空；删除被引用的属性被阻止并给出受影响实例数
  - **依赖**：1.2、1.8
  - **对应规格**：`ontology-platform-model`「模型定义与实例数据分离存储」

- [ ] 1.11 Semantic Query DSL 与执行链
  - **交付物**：DSL 解析器、类型校验、查询计划生成、执行器
  - **验收**：非法属性在访问数据源前被拒绝；返回字段为本体属性名而非列名；架构测试断言无字符串拼 SQL
  - **依赖**：1.10、0.2
  - **对应规格**：`ontology-platform-runtime`「Semantic Query 以业务对象而非库表表达」「执行链必须完整」

- [ ] 1.12 Graph Query（一跳/多跳/反向/子图/路径）
  - **交付物**：递归查询实现、深度与数量限制
  - **验收**：`Customer → Order → OrderItem → Product → Inventory` 子图查询正确；超深度请求被拒绝并说明上限
  - **依赖**：1.11
  - **对应规格**：`ontology-platform-runtime`「Graph Query 支持关系遍历」

- [ ] 1.13 Studio 前端骨架与三栏布局
  - **交付物**：React + TS + Ant Design + React Flow 的三栏工作台
  - **验收**：`npm run typecheck` 无错误；左栏选对象 → 中栏聚焦 → 右栏显示属性；API 类型由 OpenAPI 生成
  - **依赖**：1.2
  - **对应规格**：`ontology-platform-studio`「三栏式建模工作台」「前端技术栈」

- [ ] 1.14 Studio 校验结果可视化
  - **交付物**：错误列表 + 一键跳转定位
  - **验收**：校验错误点击后跳转到对应关系表单并高亮字段
  - **依赖**：1.13
  - **对应规格**：`ontology-platform-studio`「模型校验结果必须可视化且可定位」

- [ ] 1.15 Studio 发布确认
  - **交付物**：发布前变更摘要 + 影响清单确认
  - **验收**：点击发布弹出差异与受影响清单，确认后才进入审批
  - **依赖**：1.14、1.4
  - **对应规格**：`ontology-platform-studio`「发布操作需要显式确认并展示影响」

---

## Phase 2 · Business Runtime

- [ ] 2.1 Rule Engine（受限表达式）
  - **交付物**：表达式解析、类型检查、AND/OR/比较/条件/数值计算、优先级、版本、模拟测试、执行日志
  - **验收**：`overdue_days=45, unpaid_amount=12000` 命中高风险规则并记录各中间值；引用不存在属性保存即失败；脚本片段被拒绝
  - **依赖**：1.11
  - **对应规格**：`ontology-platform-logic`「Rule Engine 的规则必须有明确输入输出 Schema」「不允许执行任意脚本」

- [ ] 2.2 Metric Engine
  - **交付物**：SUM/COUNT/AVG/MIN/MAX/DISTINCT_COUNT + 公式、维度、过滤、单位、精度
  - **验收**：两个调用方得到同一指标值；响应附带定义版本与聚合方式
  - **依赖**：1.11、1.1
  - **对应规格**：`ontology-platform-logic`「Metric Engine 统一指标口径」

- [ ] 2.3 State Machine Engine
  - **交付物**：基于 `LifecycleDef`/`TransitionDef` 的转换执行、权限与业务条件校验
  - **验收**：`CREATED → SHIPPED` 被拒绝并列出合法目标；`PENDING_PAYMENT → PAID` 在无支付记录时被拒绝
  - **依赖**：1.10
  - **对应规格**：`ontology-platform-logic`「State Machine 管理对象生命周期」

- [ ] 2.4 三引擎协同
  - **交付物**：共享执行上下文、统一 Trace
  - **验收**：状态转换触发规则时，二者使用同一对象实例与模型版本，记录于同一 Trace
  - **依赖**：2.1、2.2、2.3
  - **对应规格**：`ontology-platform-logic`「三个引擎组合为 Business Logic Engine」

- [ ] 2.5 Action Engine 编排
  - **交付物**：在 `RuntimeActionEngine` 之上补齐风险评估、人工审批、结果验证、审计四段
  - **验收**：前置条件不满足时执行器不被调用；命中审批策略时暂停并生成审批单
  - **依赖**：2.4
  - **对应规格**：`ontology-platform-action`「动作执行必须走完整链路」

- [ ] 2.6 审批工作流
  - **交付物**：审批单、审批人、通过与拒绝、拒绝理由
  - **验收**：未审批通过前外部系统不被调用；拒绝后无副作用且记录审批人与理由
  - **依赖**：2.5
  - **对应规格**：`ontology-platform-action`「高危操作强制审批」

- [ ] 2.7 幂等、重试与结果验证
  - **交付物**：幂等键、超时、重试、回查验证、补偿
  - **验收**：同键重复提交只建一个任务；接口 200 但回查不存在时判失败；超时重试后超过次数告警
  - **依赖**：2.5
  - **对应规格**：`ontology-platform-action`「幂等键保证重复提交只生效一次」「结果验证而非信任 HTTP 状态码」

- [ ] 2.8 Action 审计
  - **交付物**：完整执行链路审计记录
  - **验收**：按 Trace ID 可还原发起→校验→审批→执行→验证全过程
  - **依赖**：2.7、0.3
  - **对应规格**：`ontology-platform-action`「动作执行全程可审计」

- [ ] 2.9 REST Action Executor
  - **交付物**：可配置的 REST 调用执行器
  - **验收**：可配置 URL、方法、鉴权、超时、重试；失败按策略处理
  - **依赖**：2.5
  - **对应规格**：`ontology-platform-action`

---

## Phase 3 · AI Runtime

- [ ] 3.1 Context Pipeline 九段
  - **交付物**：Task Analysis → Context Planning → Schema/Object/Graph/Rule Retrieval → Permission Filtering → Evidence Assembly → Context Package
  - **验收**：每段可独立测试；给定任务产出的 Package 只含相关子集；`model_version` 与 `generated_at` 齐全
  - **依赖**：1.12、2.4
  - **对应规格**：`ontology-platform-context`「统一的 Context Pipeline」

- [ ] 3.2 Context 权限过滤
  - **交付物**：在构建过程中执行权限过滤，用户与 Agent 取交集
  - **验收**：无权客户不出现在 Package 及其 evidence 中；Agent 权限小于用户时按 Agent 过滤
  - **依赖**：3.1、4.1
  - **对应规格**：`ontology-platform-context`「权限过滤发生在上下文构建过程中」

- [ ] 3.3 Context 证据可追溯
  - **交付物**：evidence 记录来源、规则、指标口径
  - **验收**：给定一条结论可回溯到具体对象、规则与指标定义版本
  - **依赖**：3.1
  - **对应规格**：`ontology-platform-context`「Context Package 必须可追溯」

- [ ] 3.4 MCP Server（协议适配）
  - **交付物**：工具注册、参数转换、结果返回，复用既有业务能力
  - **验收**：12 个标准工具可枚举；REST/MCP/SDK 三条路径调用同一实现（代码断言无第二份业务逻辑）
  - **依赖**：3.1、2.5
  - **对应规格**：`ontology-platform-agent`「提供标准 Agent Tools」「MCP 层只做协议适配」

- [ ] 3.5 Agent Registry 与权限
  - **交付物**：Agent 身份、Workspace、可访问对象、可执行 Action、权限策略
  - **验收**：新 Agent 初始权限为空；只授权 Customer 读时访问 Order 被拒绝；未注册 Agent 在业务层前被拒绝
  - **依赖**：4.1
  - **对应规格**：`ontology-platform-agent`「Agent Registry 管理 Agent 身份与授权」

- [ ] 3.6 Python / TypeScript SDK 与 CLI
  - **交付物**：SDK + CLI
  - **验收**：SDK 调用语义与 REST 完全一致，无额外业务逻辑
  - **依赖**：3.4
  - **对应规格**：`ontology-platform-agent`「提供多语言接入方式」

---

## Phase 4 · Enterprise Governance

- [ ] 4.1 三层权限模型（RBAC/ABAC/ReBAC）
  - **交付物**：三层判定 + 最严格者胜合成 + 七类粒度
  - **验收**：三层冲突时以拒绝为准并说明被哪层拒绝；属性级权限为遮蔽而非整体不可见；会话中撤销权限立即生效
  - **依赖**：1.10
  - **对应规格**：`ontology-platform-security`

- [ ] 4.2 拒绝可解释且不泄露
  - **交付物**：结构化拒绝响应
  - **验收**：拒绝信息只含对象标识与所需权限，绝不含业务字段值
  - **依赖**：4.1
  - **对应规格**：`ontology-platform-security`「拒绝必须可解释」

- [ ] 4.3 业务层可观测性
  - **交付物**：动作成功率、审批积压、规则命中分布、上下文构建耗时分布
  - **验收**：面板能按 Trace ID 下钻到单次任务
  - **依赖**：0.3、2.8
  - **对应规格**：`ontology-platform-governance`「可观测性不止于系统指标」

- [ ] 4.4 审计不可篡改
  - **交付物**：只追加的审计存储
  - **验收**：任何角色修改审计记录被拒绝；审计表仅有插入与查询权限
  - **依赖**：2.8
  - **对应规格**：`ontology-platform-governance`「审计记录不可篡改」

- [ ] 4.5 时态数据（Temporal Data）
  - **交付物**：对象与关系的双时间轴（业务生效时间 `valid_from`/`valid_to` + 记录时间 `recorded_at`），默认查询取「当前生效」视图，可按任一时刻回溯
  - **验收**：修改客户信用等级后，查询 `as_of=昨天` 返回旧值、查询当前返回新值，两次结果的 `recorded_at` 不同而 `valid_from` 连续；历史版本不可被后续写入覆盖
  - **依赖**：1.10
  - **对应规格**：`ontology-platform-governance`「时态数据支持按时刻回溯」

- [ ] 4.6 企业 SSO
  - **交付物**：OIDC / SAML 2.0 接入、账号与 Workspace 成员映射、会话与令牌刷新、登出
  - **验收**：用 IdP 测试账号登录后进入正确的 Workspace 并带正确角色；令牌过期后自动刷新或要求重新登录；停用账号在会话期内被拒绝；本地账号模式仍可关闭 SSO 后使用
  - **依赖**：4.1
  - **对应规格**：`ontology-platform-security`「企业身份接入」

- [ ] 4.7 高可用部署
  - **交付物**：多实例无状态部署、健康检查、优雅启停、数据库连接池与只读副本、Redis 会话外置
  - **验收**：杀掉一个实例后请求由其余实例继续服务，无 5xx 且无重复动作执行（幂等键生效）；滚动升级期间不中断；健康检查区分存活与就绪

---

## Phase 5 · 验收

- [ ] 5.1 端到端 13 步闭环
  - **交付物**：在真实数据源与真实下游系统上跑通基准任务
  - **验收**：13 步各自留有可查记录；任一步失败可通过 Trace ID 定位且前序记录完整
  - **依赖**：Phase 1–4 全部
  - **对应规格**：`ontology-platform-acceptance`

- [ ] 5.2 重复执行幂等
  - **验收**：相同幂等键重跑，下游任务数量不变
  - **依赖**：5.1
  - **对应规格**：`ontology-platform-acceptance`「闭环必须可重复执行」

- [ ] 5.3 归档与交接
  - **验收**：`verify-e2e.js` 退出码为 0；`handoff.md` 五个字段齐全
  - **依赖**：5.1、5.2
  - **对应规格**：spec-driven-flow-pro 第 9 步
