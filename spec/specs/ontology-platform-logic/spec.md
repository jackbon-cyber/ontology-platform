# ontology-platform-logic

## ADDED Requirements

### Requirement: Rule Engine 的规则必须有明确输入输出 Schema

每条业务规则 MUST 声明输入参数类型与输出类型，MUST 支持基础表达式、AND/OR、比较运算、条件判断、数值计算、对象属性引用、规则优先级、规则版本、模拟测试与执行日志。

#### Scenario: 高风险客户判定

- **WHEN** 输入 `overdue_days = 45`、`unpaid_amount = 12000`，执行规则 `IF overdue_days > 30 AND unpaid_amount > 0 THEN risk_level = HIGH`
- **THEN** 输出 `risk_level = HIGH`，并在执行日志中记录命中的条件分支与各中间值

#### Scenario: 规则可模拟测试

- **WHEN** 规则作者在 Studio 中提交一组样例输入
- **THEN** 返回输出结果与逐条条件的真假值，不写入任何业务数据

#### Scenario: 规则引用不存在的属性被拒绝

- **WHEN** 规则引用了 `ObjectType` 上不存在的属性
- **THEN** 保存或校验阶段即失败，错误定位到具体行与属性名

### Requirement: Rule Engine 不允许执行任意脚本

V1.0 MUST 只支持受限的表达式语言，MUST NOT 提供任意脚本执行能力。

#### Scenario: 脚本型规则被拒绝

- **WHEN** 规则内容包含可执行脚本片段
- **THEN** 系统拒绝保存，并说明仅支持受限表达式

### Requirement: Metric Engine 统一指标口径

系统 SHALL 支持指标定义（公式、聚合方式、维度、过滤条件、单位、精度）。V1.0 聚合 MUST 至少支持 SUM、COUNT、AVG、MIN、MAX、DISTINCT_COUNT 与基础公式运算。

#### Scenario: 同一指标跨应用一致

- **WHEN** 两个不同的 Agent 分别请求 `Customer Unpaid Amount`
- **THEN** 二者得到同一计算结果，来源为同一指标定义，而非各自在 Prompt 里重算

#### Scenario: 指标口径可溯源

- **WHEN** 查询一个指标值
- **THEN** 响应中附带该指标的定义版本、聚合方式与参与计算的过滤条件

### Requirement: State Machine 管理对象生命周期

系统 SHALL 支持对象状态机定义与执行。每次状态转换 MUST 校验：当前状态、目标状态、转换规则、用户权限、必要的业务条件。

#### Scenario: 非法状态跳转被拒绝

- **WHEN** 订单处于 `CREATED`，尝试直接跳到 `SHIPPED`
- **THEN** 系统拒绝，并列出从 `CREATED` 允许的目标状态

#### Scenario: 状态转换需满足业务条件

- **WHEN** 订单从 `PENDING_PAYMENT` 转为 `PAID`
- **THEN** 系统校验支付记录存在且金额匹配，否则拒绝并说明缺失条件

### Requirement: 三个引擎组合为 Business Logic Engine

Rule Engine、Metric Engine、State Machine MUST 作为同一业务逻辑层的三个能力协同工作，共享同一套本体模型与执行上下文。

#### Scenario: 规则与状态机协同

- **WHEN** 一次状态转换触发了绑定的规则校验
- **THEN** 规则使用与状态机相同的对象实例和模型版本执行，结果记录在同一 Trace 下
