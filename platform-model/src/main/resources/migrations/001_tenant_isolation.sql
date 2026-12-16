-- Tenant isolation migration (T2.1, T2.2, T3.1).
-- PostgreSQL only. Every statement is re-runnable where PostgreSQL permits it;
-- migrations are executed inside a single transaction by TenantMigrationRunner.

CREATE TABLE IF NOT EXISTS tenant (
  id UUID PRIMARY KEY,
  name VARCHAR(128) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  UNIQUE (name)
);

INSERT INTO tenant (id, name, enabled)
VALUES ('00000000-0000-0000-0000-000000000001', 'default', TRUE)
ON CONFLICT (name) DO NOTHING;

ALTER TABLE workspace ADD COLUMN IF NOT EXISTS tenant_id UUID;
UPDATE workspace SET tenant_id = '00000000-0000-0000-0000-000000000001'
WHERE tenant_id IS NULL;
ALTER TABLE workspace ALTER COLUMN tenant_id SET NOT NULL;

CREATE TABLE IF NOT EXISTS object_instance (
  workspace_id VARCHAR(128) NOT NULL,
  object_id VARCHAR(128) NOT NULL,
  tenant_id UUID,
  UNIQUE (workspace_id, object_id)
);

ALTER TABLE object_instance ADD COLUMN IF NOT EXISTS tenant_id UUID;
UPDATE object_instance oi
SET tenant_id = w.tenant_id
FROM workspace w
WHERE oi.tenant_id IS NULL AND oi.workspace_id = w.id;
ALTER TABLE object_instance ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE object_instance DROP CONSTRAINT IF EXISTS object_instance_workspace_id_object_id_key;
ALTER TABLE object_instance DROP CONSTRAINT IF EXISTS object_instance_tenant_workspace_object_uk;
ALTER TABLE object_instance ADD CONSTRAINT object_instance_tenant_workspace_object_uk
  UNIQUE (tenant_id, workspace_id, object_id);
CREATE INDEX IF NOT EXISTS object_instance_tenant_workspace_idx
  ON object_instance (tenant_id, workspace_id);

ALTER TABLE object_instance ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation ON object_instance;
CREATE POLICY tenant_isolation ON object_instance
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
