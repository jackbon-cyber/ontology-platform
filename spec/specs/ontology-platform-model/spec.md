# ontology-platform-model

## ADDED Requirements

### Requirement: Workspace 是最外层隔离单元

系统 SHALL 以 Workspace 作为模型与数据的隔离边界。任何持久化记录 MUST 携带 `workspace_id`，且任何查询 MUST 经过统一仓储基类强制追加该过滤条件，禁止手写绕过。

#### Scenario: 跨 Workspace 读取被拒绝

- **WHEN** 位于 Workspace A 的用户请求 Workspace B 的对象或模型
- **THEN** 系统返回权限错误，且响应中不包含 B 的任何业务数据

#### Scenario: 仓储层强制过滤

- **WHEN** 开发者编写一个未显式带 `workspace_id` 条件的查询
- **THEN** 该查询经仓储基类执行时仍被自动追加当前 Workspace 过滤，且静态检查（架构测试）在评审阶段即报错

### Requirement: Domain 在 Workspace 内划分业务领域

系统 SHALL 支持在一个 Workspace 内定义多个 Domain（如销售、供应链、财务），对象类型、关系、规则均归属某个 Domain。

#### Scenario: 对象归属领域

- **WHEN** 创建一个 `ObjectType: Customer`
- **THEN** 必须指定其所属 Domain，未指定时创建失败并提示可选领域列表

### Requirement: 模型定义与实例数据分离存储

系统 MUST 将 `ObjectType`（定义）与 `ObjectInstance`（数据）分开管理，二者的存储、生命周期与访问路径互不牵连。

#### Scenario: 修改模型不破坏实例

- **WHEN** 管理员为 `Customer` 新增一个可选属性 `credit_score`
- **THEN** 已有的 `Customer` 实例保持可读，新属性对旧实例返回空值，不触发数据回填或迁移错误

#### Scenario: 删除被实例引用的属性需先确认

- **WHEN** 管理员尝试删除仍有实例数据依赖的属性
- **THEN** 系统阻止删除，并给出受影响实例数量与迁移建议

### Requirement: 元模型覆盖 V1.0 核心实体

系统 SHALL 提供以下核心元模型：Workspace、Domain、ObjectType、Property、RelationshipType、BusinessRule、Metric、ActionDefinition、EventDefinition、Constraint、Policy、ObjectInstance、RelationshipInstance、EventRecord。

#### Scenario: 元模型可枚举

- **WHEN** 调用元模型自省接口
- **THEN** 返回上述全部实体类型及其版本号，供 Studio 与 SDK 动态渲染

### Requirement: 模型版本不可变且可回滚

每次发布 SHALL 生成一个不可变的模型版本快照，记录变更内容。运行时 MUST 只加载已发布版本，且 MUST 能回滚到任一历史稳定版本。

#### Scenario: 回滚到上一版本

- **WHEN** 新版本发布后运行时出现异常，管理员执行回滚
- **THEN** Model Registry 切换回指定历史版本，运行时缓存失效并在下次请求加载旧版本，正在进行的请求不受影响

#### Scenario: 草稿不可被运行时读取

- **WHEN** 模型处于 `DRAFT` 状态
- **THEN** 运行时加载请求被拒绝，错误信息指明当前状态与可选版本列表

### Requirement: 模型分支、差异与影响分析

系统 SHALL 支持 Model Branch、Model Diff、Dependency Check 与 Impact Analysis，在发布前识别一次模型变更会牵动的 Agent、业务应用与数据映射。

#### Scenario: 发布前看到影响面

- **WHEN** 管理员修改 `Customer` 某属性类型
- **THEN** 系统列出依赖该属性的 Agent、Action、规则、数据映射与查询语句，并标注每一项是「自动兼容」还是「需要人工调整」

### Requirement: 模型生命周期状态机

模型版本 SHALL 经历 `DRAFT → VALIDATING → VALIDATED → PENDING_APPROVAL → APPROVED → PUBLISHED → RUNTIME`，非法跳转 MUST 被拒绝。

#### Scenario: 跳过校验直接发布

- **WHEN** 处于 `DRAFT` 的模型尝试直接进入 `PUBLISHED`
- **THEN** 系统拒绝并说明必须经过校验与审批
