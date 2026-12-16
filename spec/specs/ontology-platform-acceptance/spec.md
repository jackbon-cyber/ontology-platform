# ontology-platform-acceptance

## ADDED Requirements

### Requirement: 以能否办成一件真事为验收标准

平台验收 MUST 以一个跨系统的完整业务任务的 13 步闭环为准，MUST NOT 以 ObjectType 数量、API 数量或页面数量衡量。

#### Scenario: 端到端任务闭环

基准任务：「找出华东地区逾期超过 30 天的高风险客户，分析他们的未付款订单，再给符合条件的客户建跟进任务。」

- **WHEN** 在真实数据源与真实下游系统上发起该任务
- **THEN** 依次完成并各自留下可查记录：
  1. 任务理解：识别涉及 Customer、Order、Payment
  2. 模型获取：Runtime 取得对象定义与关系定义
  3. 数据查询：经数据映射从 CRM/ERP/财务取真实数据
  4. 关系遍历：客户 → 订单 → 付款
  5. 规则计算：逾期天数、未付款金额、风险等级
  6. 权限过滤：校验用户对客户、订单、敏感字段的权限
  7. 上下文构建：Context Engine 产出结构化 Context Package
  8. 动作请求：Agent 提交 `CreateFollowUp`
  9. 执行校验：参数、对象状态、前置条件、规则、权限
  10. 人工审批：命中策略则进入审批
  11. 外部执行：调用 CRM 创建跟进任务
  12. 结果验证：确认 CRM 中确实存在并拿到任务 ID
  13. 审计追踪：记录 Agent 身份、模型版本、查询、规则、权限、审批、结果

#### Scenario: 任一步失败可定位

- **WHEN** 上述闭环在第 11 步失败
- **THEN** 通过 Trace ID 可定位到外部调用环节，且前序步骤的全部记录完整保留

### Requirement: 闭环必须可重复执行

验收任务 MUST 能在同一环境重复执行且结果稳定（幂等），MUST NOT 每次执行都在下游产生重复业务数据。

#### Scenario: 重复执行不产生重复任务

- **WHEN** 同一任务以相同幂等键重跑
- **THEN** CRM 中跟进任务数量不变

### Requirement: 演示环境与真实环境同一套代码

验收 MUST 在真实数据源与真实业务系统上完成，MUST NOT 用 mock 代替关键环节。

#### Scenario: 不允许 mock 兜底

- **WHEN** 进行最终验收
- **THEN** 数据来源为真实数据库，动作执行到真实下游接口；mock 只允许用于单元测试
