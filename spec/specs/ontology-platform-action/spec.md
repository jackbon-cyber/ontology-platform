# ontology-platform-action

## ADDED Requirements

### Requirement: Action 是本体元模型的一等对象

`ActionDefinition` MUST 作为本体元模型的一部分被定义与管理，MUST 包含：目标对象、输入 Schema、输出 Schema、前置条件、规则绑定、权限策略、审批策略、执行器、超时、重试策略、幂等机制。

#### Scenario: 动作定义可自省

- **WHEN** Agent 调用 `list_actions` 查询 `Customer` 上可用的动作
- **THEN** 返回动作清单及其输入 Schema、所需权限与是否需审批

### Requirement: 动作执行必须走完整链路

执行 MUST 依次经过：输入校验 → 对象解析 → 前置条件检查 → 业务规则评估 → 权限检查 → 风险评估 → 人工审批（如命中策略）→ 执行器 → 结果验证 → 审计追踪。

#### Scenario: 前置条件不满足

- **WHEN** 对已停用的客户执行 `CreateFollowUp`
- **THEN** 在执行器被调用之前即失败，返回「客户非活跃」及对应前置条件名称

#### Scenario: 高危操作强制审批

- **WHEN** 动作命中审批策略
- **THEN** 执行暂停并生成审批单，审批通过前不得调用外部系统

#### Scenario: 审批被拒绝

- **WHEN** 审批人拒绝该动作
- **THEN** 动作终止，状态记为已拒绝，不产生任何外部副作用，并记录审批人与理由

### Requirement: 幂等键保证重复提交只生效一次

动作执行 MUST 支持幂等键。相同幂等键的重复请求 MUST 返回首次执行的结果，MUST NOT 重复调用外部系统。

#### Scenario: Agent 重复提交

- **WHEN** 同一 Agent 因重试提交了两次相同幂等键的 `CreateFollowUp`
- **THEN** CRM 中只创建一个跟进任务，第二次返回首次的执行结果

### Requirement: 结果验证而非信任 HTTP 状态码

执行器返回后 MUST 验证预期的业务结果是否确实发生，MUST NOT 以 HTTP 200 作为业务成功的判据。

#### Scenario: 接口 200 但业务未生效

- **WHEN** CRM 接口返回 200，但回查发现跟进任务不存在
- **THEN** 动作被判定为失败，记录不一致证据，并按重试策略处理

#### Scenario: 执行成功可回查

- **WHEN** 跟进任务创建成功
- **THEN** 平台回查确认并保存外部任务 ID，作为结果验证的证据

### Requirement: 失败与半成功必须有明确处理

系统 MUST 支持执行状态、超时、重试、失败原因记录与必要的补偿机制。

#### Scenario: 超时与重试

- **WHEN** 外部接口超时
- **THEN** 动作进入重试，重试使用同一幂等键，超过最大次数后标记为失败并告警

#### Scenario: 半成功状态可识别

- **WHEN** 外部系统已执行但响应丢失
- **THEN** 通过幂等键或回查判定为已执行，不进行重复创建

### Requirement: 动作执行全程可审计

每次执行 MUST 记录：发起者身份、Agent 身份、模型版本、输入参数、规则判断、权限结果、审批过程、外部调用与最终结果，并归属同一 Trace ID。

#### Scenario: 事后追溯一次动作

- **WHEN** 审计员按 Trace ID 查询
- **THEN** 可还原从发起、校验、审批到外部执行与验证的完整链路
