# 在真实 PostgreSQL 上执行多租户隔离验收（T2/T3/T4）。
# 前置：docker run -d --name ontology-pg -e POSTGRES_PASSWORD=postgres \
#        -e POSTGRES_DB=ontology -p 55432:5432 postgres:16
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$container = if ($env:ONTOLOGY_PG_CONTAINER) { $env:ONTOLOGY_PG_CONTAINER } else { 'ontology-pg' }

docker exec $container mkdir -p /migrations | Out-Null
docker cp "$root\platform-model\src\main\resources\migrations\001_tenant_isolation.sql" "${container}:/migrations/001_tenant_isolation.sql"
if ($LASTEXITCODE -ne 0) { throw "迁移脚本拷贝失败" }
docker cp "$root\scripts\tenant-rls-e2e.sql" "${container}:/tmp/tenant-rls-e2e.sql"
if ($LASTEXITCODE -ne 0) { throw "验收脚本拷贝失败" }

docker exec $container psql -U postgres -d ontology -v ON_ERROR_STOP=1 -f /tmp/tenant-rls-e2e.sql
if ($LASTEXITCODE -ne 0) { throw "多租户 RLS 验收失败，退出码 $LASTEXITCODE" }
Write-Output "EXIT_CODE=0"
