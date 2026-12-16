# ontology-platform-runtime

## ADDED Requirements

### Requirement: Model Registry 是运行时唯一模型来源

运行时 MUST 只从 Model Registry 加载已发布、已校验的模型版本，MUST NOT 直接读取草稿。Registry SHALL 支持模型加载、版本查询、依赖管理、结构校验、发布记录、回滚与运行时缓存。

#### Scenario: 版本切换后缓存失效

- **WHEN** 新模型版本发布
- **THEN** 运行时缓存失效并在下次请求加载新版本，已在进行中的请求继续用旧版本直至结束

### Requirement: Semantic Query 以业务对象而非库表表达

系统 SHALL 提供统一的语义查询 DSL，调用方只需声明业务对象与属性条件，不需了解底层库表结构。

#### Scenario: 按业务对象查询

- **WHEN** 提交 `{"objectType":"Customer","filter":{"region":{"eq":"华东"}},"limit":100}`
- **THEN** 返回最多 100 条 `Customer` 业务对象，字段为本体定义的属性名，而非源系统的列名

#### Scenario: 带关系过滤的查询

- **WHEN** 查询中包含关系 `orders` 且带过滤 `payment_status = UNPAID`
- **THEN** 只有存在未付款订单的客户被返回，且结果中仅包含符合条件的订单

### Requirement: Semantic Query 执行链必须完整且不可省略

执行 MUST 依次经过：解析 DSL → 加载模型 → 校验对象与属性 → 校验关系有效性 → 权限判断 → 生成查询计划 → 访问数据源 → 组装业务对象 → 返回结构化结果。

#### Scenario: 非法属性被拒绝

- **WHEN** 查询引用了 `ObjectType` 上不存在的属性
- **THEN** 在访问任何数据源之前即返回校验错误，并列出可用属性

#### Scenario: 禁止直接拼接 SQL

- **WHEN** 实现语义查询执行器
- **THEN** 必须经过参数化查询计划生成，不得把 DSL 文本拼接成一条 SQL 字符串；架构测试对此有断言

### Requirement: 权限过滤是查询链的一环

权限判断 MUST 发生在查询执行过程中，MUST NOT 在返回结果之后再过滤。

#### Scenario: 无权数据不被取出

- **WHEN** 用户没有某区域客户的数据权限
- **THEN** 底层查询条件即包含该限制，返回结果中不存在这些客户，且不体现在「已被过滤掉」的数量上

### Requirement: Graph Query 支持关系遍历

系统 SHALL 支持一跳关系、多跳关系、反向关系、子图查询与路径查询，并提供查询深度限制与结果数量限制。

#### Scenario: 多跳关系查询

- **WHEN** 查询「某客户的未付款订单及其产品，以及产品的库存」
- **THEN** 平台沿 `Customer → Order → OrderItem → Product → Inventory` 遍历并返回结构化子图

#### Scenario: 深度超限被拒绝

- **WHEN** 请求深度超过配置上限
- **THEN** 系统拒绝并说明上限值，不执行查询

### Requirement: V1.0 不引入通用图计算系统

若主要业务关系可用 PostgreSQL 递归查询表达，V1.0 MUST 先实现查询引擎，独立图存储的引入 MUST 由实际数据规模与复杂度决定，而非架构图需要。

#### Scenario: 技术选型有依据

- **WHEN** 有人提议在 V1.0 引入独立图数据库
- **THEN** 必须以实测的查询延迟与数据规模数据说明现有方案不足，否则维持 PostgreSQL
