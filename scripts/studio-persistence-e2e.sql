-- Studio 五要素持久化验收（5.4）。
-- 用法：psql -v ON_ERROR_STOP=1 -f studio-persistence-e2e.sql
-- 前提：001_tenant_isolation.sql 与 002_studio_entities.sql 已执行。
-- 任何断言失败都会通过 RAISE EXCEPTION 让 psql 以非 0 退出。

\set ON_ERROR_STOP on

-- 0. 准备 V1.0 形态的基础表（与 tenant-rls-e2e.sql 一致）：
--    001 迁移假定 tenant / workspace 已存在，这里显式建出来，脚本才能独立运行。
CREATE TABLE IF NOT EXISTS tenant (
  id UUID PRIMARY KEY,
  name VARCHAR(128) NOT NULL UNIQUE,
  enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS workspace (
  id VARCHAR(128) PRIMARY KEY,
  name VARCHAR(128),
  tenant_id UUID
);

-- 准备两个租户与对应 workspace，用于验证隔离。
INSERT INTO tenant (id, name, enabled) VALUES
  ('11111111-1111-1111-1111-111111111111', 'studio-a', TRUE),
  ('22222222-2222-2222-2222-222222222222', 'studio-b', TRUE)
ON CONFLICT (name) DO NOTHING;

INSERT INTO workspace (id, tenant_id) VALUES
  ('ws-e2e-a', '11111111-1111-1111-1111-111111111111'),
  ('ws-e2e-b', '22222222-2222-2222-2222-222222222222')
ON CONFLICT (id) DO UPDATE SET tenant_id = EXCLUDED.tenant_id;

-- 清理上次运行的残留，保证可重复执行。
SET app.tenant_id = '11111111-1111-1111-1111-111111111111';
DELETE FROM relationship_instance WHERE workspace_id IN ('ws-e2e-a', 'ws-e2e-b');
DELETE FROM relationship_type WHERE workspace_id IN ('ws-e2e-a', 'ws-e2e-b');
DELETE FROM event_publication WHERE workspace_id IN ('ws-e2e-a', 'ws-e2e-b');
DELETE FROM event_definition WHERE workspace_id IN ('ws-e2e-a', 'ws-e2e-b');

-- 断言 1：关系类型可写入。
INSERT INTO relationship_type
  (id, workspace_id, tenant_id, source_object_type, target_object_type, cardinality, reverse_name)
VALUES
  ('customer_to_order', 'ws-e2e-a', '11111111-1111-1111-1111-111111111111',
   'Customer', 'Order', 'ONE_TO_MANY', 'order_of_customer');

DO $$
BEGIN
  IF (SELECT count(*) FROM relationship_type WHERE workspace_id = 'ws-e2e-a') <> 1 THEN
    RAISE EXCEPTION '断言 1 失败：关系类型未写入';
  END IF;
END
$$;

-- 断言 2：同一源对象下反向名重复必须被唯一约束拒绝。
DO $$
BEGIN
  BEGIN
    INSERT INTO relationship_type
      (id, workspace_id, tenant_id, source_object_type, target_object_type, cardinality, reverse_name)
    VALUES
      ('customer_to_payment', 'ws-e2e-a', '11111111-1111-1111-1111-111111111111',
       'Customer', 'Payment', 'ONE_TO_MANY', 'order_of_customer');
    RAISE EXCEPTION '断言 2 失败：重复反向名竟然写入成功';
  EXCEPTION
    WHEN unique_violation THEN
      NULL; -- 期望路径。
  END;
END
$$;

-- 断言 3：非法基数被 CHECK 约束拒绝。
DO $$
BEGIN
  BEGIN
    INSERT INTO relationship_type
      (id, workspace_id, tenant_id, source_object_type, target_object_type, cardinality, reverse_name)
    VALUES
      ('bad_cardinality', 'ws-e2e-a', '11111111-1111-1111-1111-111111111111',
       'A', 'B', 'SOME_TO_NONE', 'bad_reverse');
    RAISE EXCEPTION '断言 3 失败：非法基数竟然写入成功';
  EXCEPTION
    WHEN check_violation THEN
      NULL; -- 期望路径。
  END;
END
$$;

-- 断言 4：关系实例的重复边被拒绝。
INSERT INTO relationship_instance
  (id, workspace_id, tenant_id, relationship_type, from_object_id, from_object_type,
   to_object_id, to_object_type)
VALUES
  ('rel-1', 'ws-e2e-a', '11111111-1111-1111-1111-111111111111', 'customer_to_order',
   'cust-1', 'Customer', 'order-1', 'Order');

DO $$
BEGIN
  BEGIN
    INSERT INTO relationship_instance
      (id, workspace_id, tenant_id, relationship_type, from_object_id, from_object_type,
       to_object_id, to_object_type)
    VALUES
      ('rel-2', 'ws-e2e-a', '11111111-1111-1111-1111-111111111111', 'customer_to_order',
       'cust-1', 'Customer', 'order-1', 'Order');
    RAISE EXCEPTION '断言 4 失败：重复关系边竟然写入成功';
  EXCEPTION
    WHEN unique_violation THEN
      NULL; -- 期望路径。
  END;
END
$$;

-- 断言 5-7 必须用非特权角色执行：PostgreSQL 的 RLS 默认对表所有者/超级用户不生效，
-- 以 postgres 身份测试会得到「跨租户写入成功」的假阳性。
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'studio_app') THEN
    CREATE ROLE studio_app NOLOGIN;
  END IF;
END
$$;
GRANT SELECT, INSERT, UPDATE, DELETE ON relationship_type, relationship_instance,
  event_definition, event_publication TO studio_app;
GRANT USAGE ON SEQUENCE event_publication_id_seq TO studio_app;

-- 断言 5：跨租户写入被 RLS 拒绝（租户 A 的会话不能写租户 B）。
SET ROLE studio_app;
DO $$
BEGIN
  BEGIN
    INSERT INTO relationship_type
      (id, workspace_id, tenant_id, source_object_type, target_object_type, cardinality, reverse_name)
    VALUES
      ('cross_tenant', 'ws-e2e-b', '22222222-2222-2222-2222-222222222222',
       'Customer', 'Order', 'ONE_TO_ONE', 'cross_reverse');
    RAISE EXCEPTION '断言 5 失败：跨租户写入竟然成功';
  EXCEPTION
    WHEN insufficient_privilege THEN
      NULL; -- 期望路径：RLS 拒绝。
  END;
END
$$;

-- 断言 6：查询只能看到当前租户的数据。
DO $$
DECLARE
  visible INTEGER;
BEGIN
  SELECT count(*) INTO visible FROM relationship_type;
  IF visible <> 1 THEN
    RAISE EXCEPTION '断言 6 失败：租户 A 看到 % 条关系类型（期望 1）', visible;
  END IF;
END
$$;

-- 断言 7：切换租户后看不到租户 A 的数据。
SET app.tenant_id = '22222222-2222-2222-2222-222222222222';
DO $$
DECLARE
  visible INTEGER;
BEGIN
  SELECT count(*) INTO visible FROM relationship_type;
  IF visible <> 0 THEN
    RAISE EXCEPTION '断言 7 失败：租户 B 看到 % 条关系类型（期望 0）', visible;
  END IF;
END
$$;
RESET ROLE;

-- 断言 8：事件定义与发布记录可写入，且发布记录按事件可查。
SET app.tenant_id = '11111111-1111-1111-1111-111111111111';
INSERT INTO event_definition (id, workspace_id, tenant_id, name, trigger_object_type, payload_schema)
VALUES
  ('order_paid', 'ws-e2e-a', '11111111-1111-1111-1111-111111111111',
   '订单支付', 'Order', '{"orderId": "string"}'::jsonb);

INSERT INTO event_publication (workspace_id, tenant_id, event_id, payload)
VALUES
  ('ws-e2e-a', '11111111-1111-1111-1111-111111111111', 'order_paid', '{"orderId": "order-1"}'::jsonb),
  ('ws-e2e-a', '11111111-1111-1111-1111-111111111111', 'order_paid', '{"orderId": "order-2"}'::jsonb);

DO $$
DECLARE
  published INTEGER;
BEGIN
  SELECT count(*) INTO published FROM event_publication WHERE event_id = 'order_paid';
  IF published <> 2 THEN
    RAISE EXCEPTION '断言 8 失败：发布记录 % 条（期望 2）', published;
  END IF;
END
$$;

-- 断言 9：载荷 Schema 是 JSONB，可按字段查询。
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM event_definition
    WHERE id = 'order_paid' AND payload_schema ? 'orderId'
  ) THEN
    RAISE EXCEPTION '断言 9 失败：载荷 Schema 不是可按字段查询的 JSONB';
  END IF;
END
$$;

-- 断言 10：RLS 策略齐备（迁移可重复执行且不重复创建）。
DO $$
BEGIN
  IF (SELECT count(*) FROM pg_policies
      WHERE policyname = 'tenant_isolation'
        AND tablename IN ('relationship_type', 'relationship_instance',
                          'event_definition', 'event_publication')) <> 4 THEN
    RAISE EXCEPTION '断言 10 失败：RLS 策略数量不足 4';
  END IF;
END
$$;

RESET app.tenant_id;
SELECT 'STUDIO PERSISTENCE E2E: ALL ASSERTIONS PASSED' AS result;
