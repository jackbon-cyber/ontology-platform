-- T4.3 性能对比：带 tenant_id 的复合索引是否被 RLS 查询使用。
\set ON_ERROR_STOP on
BEGIN;

DROP TABLE IF EXISTS perf_object_instance CASCADE;
CREATE TABLE perf_object_instance (
  tenant_id UUID NOT NULL,
  workspace_id VARCHAR(128) NOT NULL,
  object_id VARCHAR(128) NOT NULL,
  payload TEXT
);

INSERT INTO perf_object_instance (tenant_id, workspace_id, object_id, payload)
SELECT
  ('00000000-0000-0000-0000-' || lpad((g % 10)::text, 12, '0'))::uuid,
  'ws-' || (g % 100),
  'o-' || g,
  repeat('x', 50)
FROM generate_series(1, 200000) AS g;

ANALYZE perf_object_instance;

-- 对照：无复合索引时的计划（仅记录，不设门槛）。
DO $$
DECLARE plan TEXT;
BEGIN
  EXECUTE 'EXPLAIN (FORMAT TEXT) SELECT * FROM perf_object_instance WHERE tenant_id = ''00000000-0000-0000-0000-000000000001'' AND workspace_id = ''ws-1'''
    INTO plan;
  RAISE NOTICE 'WITHOUT INDEX: %', plan;
END $$;

CREATE INDEX perf_tenant_workspace_idx ON perf_object_instance (tenant_id, workspace_id);
ANALYZE perf_object_instance;

-- 验收：加索引后计划使用该索引，且不出现全表顺序扫描。
DO $$
DECLARE plan TEXT := ''; line TEXT;
BEGIN
  FOR line IN EXECUTE 'EXPLAIN (FORMAT TEXT) SELECT * FROM perf_object_instance WHERE tenant_id = ''00000000-0000-0000-0000-000000000001'' AND workspace_id = ''ws-1'''
  LOOP
    plan := plan || line || E'\n';
  END LOOP;
  RAISE NOTICE 'WITH INDEX: %', plan;
  IF plan NOT LIKE '%perf_tenant_workspace_idx%' THEN
    RAISE EXCEPTION '复合索引未被使用: %', plan;
  END IF;
  IF plan LIKE '%Seq Scan%' THEN
    RAISE EXCEPTION '仍出现全表顺序扫描: %', plan;
  END IF;
END $$;

-- RLS 策略下同一查询依然走索引。
ALTER TABLE perf_object_instance ENABLE ROW LEVEL SECURITY;
CREATE POLICY perf_policy ON perf_object_instance
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
SET LOCAL app.tenant_id = '00000000-0000-0000-0000-000000000001';
DO $$
DECLARE plan TEXT := ''; line TEXT;
BEGIN
  FOR line IN EXECUTE 'EXPLAIN (FORMAT TEXT) SELECT * FROM perf_object_instance WHERE workspace_id = ''ws-1'''
  LOOP
    plan := plan || line || E'\n';
  END LOOP;
  RAISE NOTICE 'WITH RLS: %', plan;
  IF plan LIKE '%Seq Scan on perf_object_instance%' THEN
    RAISE EXCEPTION 'RLS 下退化为全表扫描: %', plan;
  END IF;
END $$;

ROLLBACK;
\echo 'TENANT PERFORMANCE CHECK: PASSED'
