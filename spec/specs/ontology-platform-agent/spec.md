# ontology-platform-agent

## ADDED Requirements

### Requirement: 提供标准 Agent Tools

系统 SHALL 至少提供：`get_object_schema`、`get_object`、`search_objects`、`get_relationships`、`query_subgraph`、`evaluate_rule`、`calculate_metric`、`get_business_context`、`list_actions`、`execute_action`、`get_execution_status`、`get_evidence`。

#### Schema

```json
{
  "name": "execute_action",
  "arguments": {
    "action_name": "CreateFollowUp",
    "object_type": "Customer",
    "object_id": "01HX...",
    "parameters": { "task_title": "跟进逾期", "owner": "alice" },
    "idempotency_key": "task-001-CreateFollowUp"
  }
}
```

#### Scenario: 工具清单可枚举

- **WHEN** Agent 连接到 MCP Server
- **THEN** 可通过工具列表获得全部工具及其参数 Schema

#### Scenario: 执行状态可查询

- **WHEN** 动作进入审批或重试
- **THEN** Agent 可用 `get_execution_status` 以执行 ID 查询当前状态

### Requirement: MCP 层只做协议适配

MCP Server MUST 只负责协议适配、工具注册、参数转换与结果返回，MUST NOT 重新实现业务逻辑。

#### Scenario: 统一调用路径

- **WHEN** 同一能力分别经 REST、MCP、SDK 调用
- **THEN** 三者最终调用同一套 Ontology Runtime / Business Logic / Action Engine 实现，不存在第二份业务逻辑

#### Scenario: 参数转换不改变语义

- **WHEN** MCP 层把工具参数转换为内部请求
- **THEN** 只做类型与命名转换，不添加、不推断任何业务默认值

### Requirement: 每次调用都经过身份与权限检查

调用路径 MUST 为：Authentication → Agent Identity → Permission Check → Ontology Service → Business Runtime。MUST NOT 存在绕过权限的直连路径。

#### Scenario: 未注册 Agent 被拒绝

- **WHEN** 一个未在 Agent Registry 登记的 Agent 尝试调用工具
- **THEN** 在到达业务层之前即被拒绝

### Requirement: Agent Registry 管理 Agent 身份与授权

系统 SHALL 提供 Agent Registry，记录 Agent 身份、所属 Workspace、可访问对象、可执行 Action 与权限策略。Agent MUST NOT 默认拥有管理员权限。

#### Scenario: 最小权限

- **WHEN** 新注册一个 Agent
- **THEN** 其初始权限为空，必须显式授权后才能访问对象或执行动作

#### Scenario: 授权范围受限

- **WHEN** Agent 只被授予 `Customer` 的读权限
- **THEN** 它读取 `Order` 或执行任何 Action 都会被拒绝

### Requirement: 提供多语言接入方式

系统 SHALL 提供 REST API、MCP Server、Python SDK、TypeScript SDK 与 CLI。

#### Scenario: SDK 与 REST 一致

- **WHEN** 用 Python SDK 调用语义查询
- **THEN** 请求与响应语义与直接调用 REST 完全一致，SDK 不引入额外业务逻辑
