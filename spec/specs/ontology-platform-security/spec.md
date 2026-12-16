# ontology-platform-security

## ADDED Requirements

### Requirement: 三层权限模型

系统 SHALL 同时支持 RBAC（角色权限）、ABAC（属性权限）、ReBAC（关系权限），三者的判定结果按「最严格者胜」合成。

#### Scenario: 三层同时生效

- **WHEN** 用户的角色允许查看客户，但 ABAC 限制只能看所属区域，且 ReBAC 限制只能看自己负责的客户
- **THEN** 最终只能访问同时满足三者的客户

#### Scenario: 任一层拒绝即拒绝

- **WHEN** RBAC 允许而 ABAC 拒绝
- **THEN** 访问被拒绝，并说明是被哪一层拒绝

### Requirement: 权限粒度覆盖全部对象类别

权限 MUST 覆盖 Workspace、Domain、ObjectType、ObjectInstance、Property、Relationship、Action 七类。

#### Scenario: 属性级权限

- **WHEN** 用户有权查看客户但对 `credit_level` 属性无权
- **THEN** 返回客户信息时该属性被遮蔽（返回空或脱敏标记），而非整个对象不可见

#### Scenario: 关系级权限

- **WHEN** 用户无权访问 `Customer → Payment` 关系
- **THEN** 关系遍历在该跳即终止，不返回付款数据

### Requirement: 权限检查贯穿每一个执行环节

权限 MUST 在对象查询、关系遍历、Context 构建与 Action 执行四处分别检查，MUST NOT 只在登录时判定一次。

#### Scenario: 上下文构建中同样检查

- **WHEN** 用户登录后权限在会话期间被撤销
- **THEN** 下一次 Context 构建即体现新权限，无需重新登录

### Requirement: 拒绝必须可解释

权限拒绝 SHALL 返回被拒绝的对象、所需权限与被拒绝的层（RBAC/ABAC/ReBAC），且 MUST NOT 泄露无权访问的数据内容。

#### Scenario: 拒绝信息不泄露数据

- **WHEN** 访问被拒绝
- **THEN** 错误信息只包含对象标识与权限要求，不包含该对象的任何业务字段值

### Requirement: 企业身份接入

系统 SHALL 支持通过 OIDC 或 SAML 2.0 接入企业身份提供方（IdP），并 MUST 能把 IdP 身份映射到 Workspace 成员与角色。本地账号模式 MUST 可独立开关。

#### Scenario: SSO 登录

- **WHEN** 用户通过 IdP 登录
- **THEN** 进入其所属 Workspace，并携带映射后的角色

#### Scenario: 账号被停用

- **WHEN** IdP 中该账号被停用
- **THEN** 在会话有效期内后续请求即被拒绝，无需等待令牌自然过期

#### Scenario: 无 SSO 环境仍可用

- **WHEN** 未配置 IdP
- **THEN** 本地账号登录仍可用，系统不因缺少 SSO 配置而启动失败

