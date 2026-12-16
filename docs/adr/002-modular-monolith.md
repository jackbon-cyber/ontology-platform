# ADR-002 · V1.0 采用模块化单体，不拆微服务

- 状态：已接受
- 日期：2026-12-16

## 背景

平台能力划分为 identity、workspace、ontology-model、ontology-registry、data-integration、data-mapping、ontology-runtime、graph-query、rule-engine、metric-engine、action-engine、context-engine、agent-integration、security、governance、observability 等多个模块。
需要决定 V1.0 是部署为一个进程还是多个服务。

## 决定

**V1.0 部署为模块化单体（modular monolith）**，各模块之间保持清晰接口与数据库边界，为将来拆分留余地。

## 理由

- 早期最大的风险是「核心模型与运行机制是否稳固」，不是「服务数量是否够多」。
- 一上来拆十几个微服务，研发时间会大量消耗在服务发现、网络调用、分布式事务、部署运维上，而这些**替代不了本体能力本身**。
- 模块边界清楚时，单体内部的调用是廉价的；边界不清时，微服务只会把混乱搬到网络上。

## 后果

- 模块间只通过接口调用，禁止跨模块直接访问对方的表。
- 每个模块内部保持分层：`API → Application → Domain → Infrastructure`。
- 拆分时机由实际负载与团队边界决定，不由架构图决定。

## 放弃的方案

- **一开始就微服务**：早期复杂度成本高，收益（独立伸缩、独立部署）在单客户场景下用不上。
