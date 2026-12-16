# ontology-platform-studio

## ADDED Requirements

### Requirement: 三栏式建模工作台

Studio SHALL 提供：左栏模型导航树（Workspace/Domain/ObjectType/Properties/Relations）、中栏可视化建模区、右栏属性配置区（ObjectType/Properties/Relations/Rules/Permissions），底部为校验、错误、模型变更与发布。

#### Scenario: 从导航定位到对象

- **WHEN** 用户在左栏点选 `Customer`
- **THEN** 中栏聚焦该对象及其关系，右栏展示其属性、规则绑定与权限配置

#### Scenario: 可视化编辑关系

- **WHEN** 用户在中栏从 `Customer` 拉线到 `Order`
- **THEN** 右栏出现关系配置表单（名称、基数、方向、反向关系、访问权限），保存后写入草稿模型

### Requirement: 前端技术栈

Studio MUST 使用 React + TypeScript，图形建模使用 React Flow，组件库使用 Ant Design。

#### Scenario: 类型安全

- **WHEN** 前端调用平台 API
- **THEN** 请求与响应类型由 OpenAPI 生成，`npm run typecheck` 无错误

### Requirement: 模型校验结果必须可视化且可定位

Studio SHALL 展示校验错误，每条错误 MUST 定位到具体对象、属性或关系，并能一键跳转到对应编辑位置。

#### Scenario: 错误可跳转

- **WHEN** 校验报告「`Order` 关系指向不存在的目标对象类型 `OrderX`」
- **THEN** 点击该错误跳转到该关系的配置表单并高亮字段

### Requirement: 设计态与运行态在界面上明确区分

Studio MUST 明确标示当前编辑的是草稿还是某个已发布版本，MUST NOT 让用户在不知情的情况下修改运行时正在使用的模型。

#### Scenario: 编辑草稿时提示

- **WHEN** 用户打开一个已有发布版本的模型继续编辑
- **THEN** 界面顶部明确显示「编辑中：草稿（基于 v1.2.0）」并提供查看运行中版本的入口

### Requirement: 发布操作需要显式确认并展示影响

发布 MUST 是一个显式动作，执行前 MUST 展示模型差异与影响分析结果。

#### Scenario: 发布前确认

- **WHEN** 用户点击发布
- **THEN** 弹出变更摘要（新增/修改/删除项）与受影响 Agent、规则、动作清单，确认后才进入审批
