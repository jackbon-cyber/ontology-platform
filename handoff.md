# 交接说明 · Enterprise Ontology Platform V1.0

## 交付范围

| 阶段 | 任务 | 状态 |
|---|---|---|
| Phase 0 工程底座 | 0.1 / 0.2 / 0.2b / 0.3 | 完成 |
| Phase 1 Ontology Core | 1.1–1.15（含 Studio 前端） | 完成 |
| Phase 2 Business Runtime | 2.1–2.9 | 完成 |
| Phase 3 AI Runtime | 3.1–3.6 | 完成 |
| Phase 4 Enterprise Governance | 4.1–4.7 | 完成 |
| Phase 5 验收 | 5.1 / 5.2 / 5.3 | 完成 |

## 验证方式

```bash
# 后端全量：单测 + 13 步 E2E（真实 H2 + 真实 HTTP 下游）
mvn -o verify

# 前端
cd studio-web && npm install && npm run typecheck && npm test

# Python SDK
cd platform-agent/sdk/python && python -m unittest discover -s tests

# 一键验收
node scripts/verify-e2e.js
```

## 关键决策

- 复用 `ontology-core` 并 vendor 进仓库（ADR-004），仓库可独立构建。
- 事务模式：核心业务使用本地事务；跨系统一致性通过幂等键 + 审批 + 结果回查保证，未引入 Seata（当前场景无 AT 前提中的 undo_log）。
- 连接器统一 `OntologyConnector` 接口；REST/CSV/Excel 与 PG/MySQL 四类实现互不耦合。
- 13 步闭环以真实 H2 数据与真实 HTTP 下游验证，mock 只用于单元测试。

## 已知边界 / 后续演进

- SSO 目前完成身份映射与会话校验层，具体 OIDC/SAML 协议握手由部署网关承担。
- 多租户预留：所有表与唯一索引带 `workspace_id`，`tenant_id` 迁移路径由 ADR-003 描述。
- 前端 API 层为可替换的内存桩，接入真实后端时替换 `studio-web/src/api/client.ts` 实现即可。
- 生产高可用需外部 Redis 会话与共享幂等存储，代码层已留扩展点。

## 仓库地址

待推送后补充。
