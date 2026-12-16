# ADR-004：内核内聚进平台仓库，保持可独立构建

- 状态：已接受
- 日期：2026-12-16
- 相关：ADR-001（复用 ontology-core）

## 背景

平台仓库初期通过 `relativePath` 继承仓库外的 `ontology-codegen-parent`，
并依赖同一构建里的兄弟模块 `ontology-core`。这样做本地开发很省事，
但 `d:\myproject` 本身不是 git 仓库，`ontology-core` 也不被任何子仓库跟踪。

于是把 `ontology-platform` 单独推送到 GitHub 之后，克隆者拿到的是一个
**无法构建**的仓库：父 POM 找不到，内核依赖也解析不到。

## 决策

把 `ontology-core`、它测试依赖的示例本体目录 `ontology/`，
以及被引用的 `docs/mdm-extension-request.md` 一并纳入本仓库，
并让根 `pom.xml` 成为真正的父工程（自带 properties、dependencyManagement、pluginManagement）。

## 理由

- **可独立构建**：克隆后 `mvn test` 即可通过，不依赖任何仓库外的兄弟目录。
- **单一事实来源**：内核与平台在同一仓库同一构建里演进，避免版本漂移。
- **保留语义内核**：仍然复用 ontology-core 的元模型（ADR-001 不变），只是改变了它的物理位置。

## 不选的方案

| 方案 | 不选的原因 |
|---|---|
| 发布 ontology-core 到 Maven 仓库 | 需要额外的仓库与凭据，V1.0 阶段增加运维成本 |
| git submodule | 克隆需额外 `--recurse-submodules`，子模块状态容易漂移 |
| 保持仓库外依赖 | 仓库无法独立构建，等于把「能跑」建立在别人的磁盘布局上 |

## 影响

- 内核的元模型改动（如新增 `MetricDef`）现在落在本仓库内，不再需要跨仓库同步。
- 原有 `d:\myproject` 下的内核工程保留，用于代码生成器那一侧；本仓库是内聚副本。
- 后续若内核需要回灌到代码生成器，按 ADR-001 的「只增不改」原则合并。
