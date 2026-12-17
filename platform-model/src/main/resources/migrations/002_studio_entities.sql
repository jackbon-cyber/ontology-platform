-- Studio 五要素持久化（5.4）。
-- PostgreSQL only. 依赖 001_tenant_isolation.sql 建立的 tenant / workspace 表。
-- 每条语句都可重复执行：迁移可能被重跑，失败重试不应留下半成品。

-- 关系类型（模型层的边）。
CREATE TABLE IF NOT EXISTS relationship_type (
  id VARCHAR(128) NOT NULL,
  workspace_id VARCHAR(128) NOT NULL,
  tenant_id UUID NOT NULL,
  source_object_type VARCHAR(128) NOT NULL,
  target_object_type VARCHAR(128) NOT NULL,
  cardinality VARCHAR(32) NOT NULL,
  reverse_name VARCHAR(128) NOT NULL,
  PRIMARY KEY (tenant_id, workspace_id, id),
  -- 反向名在同一源对象下唯一：否则从目标端反查时无法确定用哪个名字。
  CONSTRAINT relationship_type_reverse_uk
    UNIQUE (tenant_id, workspace_id, source_object_type, reverse_name),
  CONSTRAINT relationship_type_cardinality_ck
    CHECK (cardinality IN ('ONE_TO_ONE', 'ONE_TO_MANY', 'MANY_TO_ONE', 'MANY_TO_MANY'))
);

-- 关系实例（两个具体对象之间的边）。
CREATE TABLE IF NOT EXISTS relationship_instance (
  id VARCHAR(128) NOT NULL,
  workspace_id VARCHAR(128) NOT NULL,
  tenant_id UUID NOT NULL,
  relationship_type VARCHAR(128) NOT NULL,
  from_object_id VARCHAR(128) NOT NULL,
  from_object_type VARCHAR(128) NOT NULL,
  to_object_id VARCHAR(128) NOT NULL,
  to_object_type VARCHAR(128) NOT NULL,
  attributes JSONB NOT NULL DEFAULT '{}'::jsonb,
  PRIMARY KEY (tenant_id, workspace_id, id),
  -- 同一条边不应被重复录入两次。
  CONSTRAINT relationship_instance_edge_uk
    UNIQUE (tenant_id, workspace_id, relationship_type, from_object_id, to_object_id)
);

CREATE INDEX IF NOT EXISTS relationship_instance_from_idx
  ON relationship_instance (tenant_id, workspace_id, from_object_id);
CREATE INDEX IF NOT EXISTS relationship_instance_to_idx
  ON relationship_instance (tenant_id, workspace_id, to_object_id);

-- 事件定义。
CREATE TABLE IF NOT EXISTS event_definition (
  id VARCHAR(128) NOT NULL,
  workspace_id VARCHAR(128) NOT NULL,
  tenant_id UUID NOT NULL,
  name VARCHAR(128) NOT NULL,
  trigger_object_type VARCHAR(128) NOT NULL,
  payload_schema JSONB NOT NULL DEFAULT '{}'::jsonb,
  PRIMARY KEY (tenant_id, workspace_id, id)
);

-- 事件发布记录：只追加，不更新不删除。
CREATE TABLE IF NOT EXISTS event_publication (
  id BIGSERIAL PRIMARY KEY,
  workspace_id VARCHAR(128) NOT NULL,
  tenant_id UUID NOT NULL,
  event_id VARCHAR(128) NOT NULL,
  payload JSONB NOT NULL DEFAULT '{}'::jsonb,
  published_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS event_publication_event_idx
  ON event_publication (tenant_id, workspace_id, event_id, published_at);

-- 与 001 一致：每张业务表都按 tenant_id 开启行级安全。
DO $$
DECLARE
  target_table TEXT;
BEGIN
  FOREACH target_table IN ARRAY ARRAY[
    'relationship_type', 'relationship_instance', 'event_definition', 'event_publication'
  ]
  LOOP
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', target_table);
    EXECUTE format('DROP POLICY IF EXISTS tenant_isolation ON %I', target_table);
    EXECUTE format(
      'CREATE POLICY tenant_isolation ON %I USING '
      '(tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid)',
      target_table);
  END LOOP;
END
$$;
