# ontology-platform-context

## ADDED Requirements

### Requirement: 统一的 Context Pipeline

系统 SHALL 提供统一的上下文构建流水线，依次经过：Task Analysis → Context Planning → Schema Retrieval → Object Retrieval → Graph Retrieval → Rule Retrieval → Permission Filtering → Evidence Assembly → Context Package。

#### Scenario: 为任务构建上下文

- **WHEN** Agent 提交任务「分析华东逾期客户并建跟进任务」
- **THEN** Task Analysis 识别出涉及 Customer、Order、Payment，Context Planning 据此确定需要的对象、关系与规则，最终产出 Context Package

#### Scenario: 各段职责不可合并跳过

- **WHEN** 实现 Context Pipeline
- **THEN** 每一段都必须可独立观测与测试，不得把检索、权限过滤与证据组装合并成一个黑盒方法

### Requirement: 上下文不得全量塞入 Prompt

系统 MUST 只提供与当前任务相关的对象、关系、规则与指标，MUST NOT 把整个 Workspace 的数据交给 Agent。

#### Scenario: 上下文有界

- **WHEN** Workspace 中有十万个客户而任务只涉及华东逾期客户
- **THEN** Context Package 只包含相关子集，并在 evidence 中说明筛选依据

### Requirement: 权限过滤发生在上下文构建过程中

权限 MUST 在构建 Context 时执行，MUST NOT 先把全部数据交给 Agent 再依赖 Agent 自律。

#### Scenario: 无权对象不进入上下文

- **WHEN** 用户无权访问某些客户
- **THEN** 这些客户根本不出现在 Context Package 中，也不出现在任何 evidence 引用里

#### Scenario: Agent 身份同样受限

- **WHEN** Agent 自身的权限小于发起用户
- **THEN** 取二者交集，按更严格的一方过滤

### Requirement: Context Package 必须可追溯

Context Package MUST 包含 `task_id`、`model_version`、`objects`、`relationships`、`rules`、`metrics`、`evidence`、`security_context`、`generated_at`。

#### Scenario: 出错时回溯

- **WHEN** Agent 给出错误结论
- **THEN** 可依据该 Package 的 `model_version` 与 `evidence` 定位它当时看到了哪些对象、用了哪条规则

#### Scenario: 证据引用真实来源

- **WHEN** 某条结论引用了指标值
- **THEN** evidence 中记录该指标的计算来源与所用过滤条件，而非只有最终数字
