-- 真实 PostgreSQL 上的多租户隔离验收（T2.1/T2.2/T3.1/T3.2/T3.3/T4.1）。
-- 由 scripts/verify-tenant-rls.ps1 在 postgres:16 容器内执行。
-- 断言失败即抛出异常，psql 以非零退出码结束。

\set ON_ERROR_STOP on
BEGIN;

-- 0. 清理并准备 V1.0 形态的基础表（只带 workspace_id）。
DROP TABLE IF EXISTS object_instance CASCADE;
DROP TABLE IF EXISTS workspace CASCADE;
DROP TABLE IF EXISTS tenant CASCADE;

-- 两个租户：A 与 B。Workspace 分属不同租户，才能验证真实隔离。
CREATE TABLE tenant (
  id UUID PRIMARY KEY,
  name VARCHAR(128) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  UNIQUE (name)
);
INSERT INTO tenant (id, name, enabled) VALUES
  ('11111111-1111-1111-1111-111111111111', 'tenant-a', TRUE),
  ('22222222-2222-2222-2222-222222222222', 'tenant-b', TRUE);

CREATE TABLE workspace (
  id VARCHAR(128) PRIMARY KEY,
  name VARCHAR(128) NOT NULL,
  tenant_id UUID
);
CREATE TABLE object_instance (
  workspace_id VARCHAR(128) NOT NULL,
  object_id VARCHAR(128) NOT NULL,
  payload TEXT,
  UNIQUE (workspace_id, object_id)
);

INSERT INTO workspace (id, name, tenant_id) VALUES
  ('ws-a', 'A', '11111111-1111-1111-1111-111111111111'),
  ('ws-b', 'B', '22222222-2222-2222-2222-222222222222'),
  ('ws-c', 'C', '11111111-1111-1111-1111-111111111111');
INSERT INTO object_instance (workspace_id, object_id, payload) VALUES
  ('ws-a', 'o1', 'A-data'),
  ('ws-b', 'o2', 'B-data'),
  ('ws-c', 'o3', 'C-data');

-- 1. 执行真实迁移脚本（可重入）。
\i /migrations/001_tenant_isolation.sql

-- 2. 回填正确性：没有 NULL，且与 workspace 归属一致。
DO $$
DECLARE null_count INT; mismatch INT;
BEGIN
  SELECT count(*) INTO null_count FROM object_instance WHERE tenant_id IS NULL;
  IF null_count <> 0 THEN
    RAISE EXCEPTION '回填遗漏: % 行为 NULL', null_count;
  END IF;
  SELECT count(*) INTO mismatch
  FROM object_instance oi JOIN workspace w ON w.id = oi.workspace_id
  WHERE oi.tenant_id <> w.tenant_id;
  IF mismatch <> 0 THEN
    RAISE EXCEPTION '回填与 Workspace 归属不一致: % 行', mismatch;
  END IF;
END $$;

-- 3. 迁移可重入：重复执行不报错。
\i /migrations/001_tenant_isolation.sql

-- 4. 唯一约束已以 tenant_id 为前缀。
DO $$
DECLARE prefix_ok INT;
BEGIN
  SELECT count(*) INTO prefix_ok
  FROM pg_constraint c
  WHERE c.conname = 'object_instance_tenant_workspace_object_uk'
    AND pg_get_constraintdef(c.oid) LIKE 'UNIQUE (tenant_id, workspace_id, object_id)';
  IF prefix_ok <> 1 THEN
    RAISE EXCEPTION '唯一约束不是以 tenant_id 为前缀的复合约束';
  END IF;
END $$;

-- 5. RLS 已启用。
DO $$
DECLARE rls BOOLEAN;
BEGIN
  SELECT relrowsecurity INTO rls FROM pg_class WHERE relname = 'object_instance';
  IF rls IS NOT TRUE THEN
    RAISE EXCEPTION 'RLS 未启用';
  END IF;
END $$;

-- 6. 应用角色不是表属主，也不是超级用户/ BYPASSRLS。
-- 先撤销旧授权再删角色，保证脚本可重复执行（首次运行时角色不存在，IF EXISTS 兜住）。
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'app_user') THEN
    REVOKE ALL ON object_instance FROM app_user;
    REVOKE ALL ON workspace FROM app_user;
    REVOKE ALL ON SCHEMA public FROM app_user;
    DROP OWNED BY app_user;
    DROP ROLE app_user;
  END IF;
END $$;
CREATE ROLE app_user LOGIN PASSWORD 'app';
GRANT SELECT, INSERT, UPDATE, DELETE ON object_instance TO app_user;
GRANT SELECT ON workspace TO app_user;
GRANT USAGE ON SCHEMA public TO app_user;
DO $$
DECLARE superuser BOOLEAN; bypass BOOLEAN;
BEGIN
  SELECT rolsuper, rolbypassrls INTO superuser, bypass FROM pg_roles WHERE rolname = 'app_user';
  IF superuser OR bypass THEN
    RAISE EXCEPTION '应用角色不得是超级用户或 BYPASSRLS';
  END IF;
END $$;

-- 7. 跨租户矩阵：以应用角色在真实连接上验证。
SET LOCAL ROLE app_user;

-- 7a. 未设置 app.tenant_id：安全失败，查不到任何行。
DO $$
DECLARE visible INT;
BEGIN
  RESET app.tenant_id;
  SELECT count(*) INTO visible FROM object_instance;
  IF visible <> 0 THEN
    RAISE EXCEPTION '未设置租户上下文时仍能读到 % 行，隔离失败', visible;
  END IF;
END $$;

-- 7b. 设置租户 A：只能看到属于租户 A 的 ws-a 与 ws-c 的行。
SET LOCAL app.tenant_id = '11111111-1111-1111-1111-111111111111';
DO $$
DECLARE visible INT; foreign_rows INT;
BEGIN
  SELECT count(*) INTO visible FROM object_instance;
  SELECT count(*) INTO foreign_rows
  FROM object_instance oi JOIN workspace w ON w.id = oi.workspace_id
  WHERE w.tenant_id <> '11111111-1111-1111-1111-111111111111';
  IF visible <> 2 THEN
    RAISE EXCEPTION '租户 A 应看到 2 行，实际 %', visible;
  END IF;
  IF foreign_rows <> 0 THEN
    RAISE EXCEPTION '租户 A 看到了其他租户的 % 行', foreign_rows;
  END IF;
END $$;

-- 7c. 伪造其它租户的上下文值也无法越权（值不存在 → 0 行）。
SET LOCAL app.tenant_id = '99999999-9999-9999-9999-999999999999';
DO $$
DECLARE visible INT;
BEGIN
  SELECT count(*) INTO visible FROM object_instance;
  IF visible <> 0 THEN
    RAISE EXCEPTION '伪造租户上下文读到了 % 行', visible;
  END IF;
END $$;

-- 7d. 写入必须带本租户：跨租户写入被策略拒绝。
SET LOCAL app.tenant_id = '11111111-1111-1111-1111-111111111111';
DO $$
BEGIN
  INSERT INTO object_instance (workspace_id, object_id, tenant_id, payload)
  VALUES ('ws-b', 'evil', '22222222-2222-2222-2222-222222222222', 'x');
  RAISE EXCEPTION '跨租户写入本应被 RLS 拒绝';
EXCEPTION
  WHEN insufficient_privilege THEN NULL;
END $$;

RESET ROLE;

-- 8. 非租户表（workspace）保持可管理，不因 RLS 阻断运维。
DO $$
DECLARE total INT;
BEGIN
  SELECT count(*) INTO total FROM workspace;
  IF total <> 3 THEN
    RAISE EXCEPTION 'workspace 行数异常: %', total;
  END IF;
END $$;

COMMIT;
\echo 'TENANT RLS E2E: ALL ASSERTIONS PASSED'
