# ontology-platform-governance

## ADDED Requirements

### Requirement: 治理内置而非事后补齐

安全、版本、运行追踪 MUST 从第一版就作为平台内置能力，MUST NOT 等到上线后再补。

#### Scenario: 新能力默认带治理

- **WHEN** 新增一个动作或查询能力
- **THEN** 它必须同时具备权限声明、审计记录与追踪埋点，否则不能合并

### Requirement: 统一 Trace ID 串联全链路

系统 MUST 用统一 Trace ID 串联 API、Runtime、Rule Engine、Context Engine、Action Engine 与外部系统的执行记录。可观测性 SHALL 以 OpenTelemetry 作为日志、指标与链路的底座。

#### Scenario: 还原一次业务任务

- **WHEN** 审计员用 Trace ID 查询一次「建跟进任务」任务
- **THEN** 能看到：谁发起、哪个 Agent、哪个模型版本、查了哪些对象、用了哪条规则、是否通过权限、是否走审批、外部接口是否成功、业务结果是否验证

#### Scenario: 错误可定位

- **WHEN** 任务在某一步失败
- **THEN** Trace 明确指出失败环节（如 Permission Check 或 Executor），并附上该环节的输入摘要

### Requirement: 可观测性不止于系统指标

可观测性 MUST 能回答业务层问题，MUST NOT 只提供 CPU、内存、接口耗时。

#### Scenario: 业务视角的监控

- **WHEN** 运维查看面板
- **THEN** 除系统指标外，还能看到动作成功率、审批积压、规则命中分布、上下文构建耗时分布

### Requirement: 模型治理覆盖完整生命周期

系统 SHALL 支持 Model Version、Model Branch、Model Diff、Dependency Check、Impact Analysis、Publish Management、Rollback。

#### Schema

```json
{
  "change_id": "chg-2026-1216-001",
  "model": "Customer",
  "kind": "PROPERTY_TYPE_CHANGED",
  "from": "STRING",
  "to": "INTEGER",
  "impact": {
    "agents": ["customer-risk-agent"],
    "actions": ["UpdateCustomerRisk"],
    "rules": ["CustomerHighRisk"],
    "mappings": ["crm_customer.credit_level"],
    "verdict": "NEEDS_MANUAL_ADJUSTMENT"
  }
}
```

#### Scenario: 影响分析在发布前完成

- **WHEN** 修改一个被广泛引用的属性
- **THEN** 发布前必须展示完整影响清单，并逐项标注兼容性与处理建议

#### Scenario: 变更可回滚

- **WHEN** 已发布版本出现问题
- **THEN** 可回滚至任一历史版本，且回滚本身被记录为一次可审计的模型变更

### Requirement: 审计记录不可篡改

审计记录 MUST 只追加、不可修改或删除，并保留足够信息用于事后追溯。

#### Scenario: 审计记录不可编辑

- **WHEN** 任何角色尝试修改已写入的审计记录
- **THEN** 操作被拒绝；审计表只有插入与查询权限

### Requirement: 时态数据支持按时刻回溯

对象与关系 SHALL 同时记录业务生效时间（`valid_from` / `valid_to`）与记录时间（`recorded_at`）。默认查询返回当前生效视图，并支持按任一历史时刻查询。

#### Scenario: 属性变更后可查旧值

- **WHEN** 客户的信用等级从 `A` 改为 `B`
- **THEN** 查询当前时刻返回 `B`，查询变更前时刻返回 `A`，两条记录的 `recorded_at` 不同、`valid_from` 连续

#### Scenario: 历史版本不可被覆盖

- **WHEN** 同一属性再次被修改
- **THEN** 上一次的历史记录保持不变，只新增一条记录，不存在原地更新

#### Scenario: 关系也有时态

- **WHEN** 客户与订单的关系被解除
- **THEN** 该关系记录 `valid_to`，按历史时刻查询仍能看到当时的关系

### Requirement: 高可用部署

系统 MUST 支持多实例无状态部署、健康检查、优雅启停，并保证实例故障时不中断服务、不重复执行业务动作。

#### Scenario: 实例故障不中断

- **WHEN** 运行中的某个实例被强制终止
- **THEN** 请求由其余实例继续处理，不出现 5xx，正在进行的动作由幂等键保证不被重复执行

#### Scenario: 滚动升级不中断

- **WHEN** 执行滚动升级
- **THEN** 旧实例在完成手上的请求后才退出，新实例通过就绪检查后才接收流量

#### Scenario: 存活与就绪分离

- **WHEN** 实例进程存活但数据库连接不可用
- **THEN** 存活检查通过（不重启），就绪检查失败（不接流量）

