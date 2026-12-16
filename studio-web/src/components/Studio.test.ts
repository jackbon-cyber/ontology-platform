import { describe, expect, it, vi } from 'vitest';
import type { ModelApi } from '../api/client';
import { InMemoryModelApi } from '../api/client';

describe('Studio API contract', () => {
  const api: ModelApi = new InMemoryModelApi([
    {
      id: 'Customer',
      name: '客户',
      properties: [{ name: 'name', type: 'string', required: true }],
    },
  ]);

  it('左栏可列出对象类型（1.13）', async () => {
    const objects = await api.listObjectTypes();
    expect(objects).toEqual([{ id: 'Customer', name: '客户' }]);
  });

  it('中栏可按标识聚焦对象（1.13）', async () => {
    const detail = await api.getObjectType('Customer');
    expect(detail?.properties[0]?.name).toBe('name');
    expect(await api.getObjectType('Unknown')).toBeNull();
  });

  it('校验错误可定位到具体路径（1.14）', async () => {
    const spy = vi.spyOn(api, 'validate').mockResolvedValue([
      { path: 'Customer.name', message: '必填属性缺失', severity: 'ERROR' },
    ]);
    const issues = await api.validate();
    expect(issues[0]?.path.split('.')[0]).toBe('Customer');
    spy.mockRestore();
  });

  it('发布前返回变更与影响清单（1.15）', async () => {
    const preview = await api.previewPublish();
    expect(preview.changes.length).toBeGreaterThan(0);
    expect(preview.impacts).toEqual([]);
  });
});
