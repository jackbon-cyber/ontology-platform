# ADR 005 · 本体工作台补齐五要素与持久化

- 状态：已采纳
- 日期：2026-12-17
- 相关：`docs/adr/002-modular-monolith.md`、`docs/adr/003-multi-tenant-evolution.md`

## 背景

Studio 前端只有对象类型的只读展示与发布预览，缺属性编辑、关系、图视图与实例浏览；
后端也没有事件（Event）要素。平台已有的 `RelationshipInstanceStore`、`GraphQueryService`、
`RuleEngine`、`ActionEngine`、`AuthorizationEngine` 都没有对外端点。

## 决策

1. **先内存打通，再落 PostgreSQL。** 不变量与 HTTP 契约先用内存实现钉住
   （与 `InMemoryModelRegistry` 的既有做法一致），持久化实现随后替换，接口不变。
2. **关系两层都做。** `RelationshipType`（源对象、目标对象、基数、反向关系）
   是模型层定义；`RelationshipInstance` 是实例层数据。两者都通过 REST 暴露。
3. **图视图只做模型层。** 展示对象类型与关系类型构成的静态图，使用已安装但闲置的
   `@xyflow/react`。实例级关系图留待后续（数据量与交互复杂度另需评估）。
4. **事件纳入本期。** 后端新增 `EventDefinition`（事件类型定义）与发布记录，
   前端可查看与编辑。
5. **动作与规则可编辑。** 复用 `platform-logic` 的 `RuleEngine`/`RuleDefinition`
   与 `platform-action` 的 `ActionEngine`，只新增编辑与查询端点，不重写执行逻辑。
6. **权限接入现有 RBAC。** 写操作经由 `AuthorizationEngine` 校验，
   沿用 `platform-security` 的 `AccessRequest`/`Session`，不另建权限体系。

## 放弃的方案

- *只做实例级关系*：无法表达「关系类型」这一模型层概念，与主规格
  `ontology-model` 的 Link Type 定义不符。
- *图视图直接画实例关系*：数据量不可控，且实例关系需要先有实例数据，
  会在没有数据的 Workspace 上显示空白。
- *自建一套权限判断*：与 `platform-security` 重复，违反分层与复用约束。
- *一次性只做 PostgreSQL*：迁移脚本会与业务逻辑同时演化，出问题时难以区分
  是契约错还是存储错。

## 影响

- 新增 REST 端点集中在 `platform-app`（协议适配层），业务全部复用既有模块。
- `studio-web` 的 `ModelApi` 接口扩展，组件按能力分栏渲染。
- 数据库需要新增 `relationship_type`、`event_definition` 等表及迁移脚本。
