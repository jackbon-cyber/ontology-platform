import { describe, expect, it } from 'vitest';
import { InMemoryModelApi } from '../api/client';
import type { ObjectTypeDefinition } from '../api/types';

/** 构造一个最小可用模型。 */
function createApi(): InMemoryModelApi {
  const objects: ObjectTypeDefinition[] = [
    { id: 'Customer', name: '客户', properties: [{ name: 'name', type: 'string', required: true }] },
    { id: 'Order', name: '订单', properties: [] },
  ];
  return new InMemoryModelApi(objects);
}

describe('Studio 五要素 API 契约', () => {
  it('关系类型可创建、列出与删除', async () => {
    const api = createApi();
    const created = await api.createRelationshipType({
      id: 'customer_to_order',
      sourceObjectType: 'Customer',
      targetObjectType: 'Order',
      cardinality: 'ONE_TO_MANY',
      reverseName: 'order_of_customer',
    });
    expect(created.id).toBe('customer_to_order');
    expect(await api.listRelationshipTypes()).toHaveLength(1);

    await api.deleteRelationshipType('customer_to_order');
    expect(await api.listRelationshipTypes()).toHaveLength(0);
  });

  it('重复创建关系类型会失败而不是静默覆盖', async () => {
    const api = createApi();
    const input = {
      id: 'customer_to_order',
      sourceObjectType: 'Customer',
      targetObjectType: 'Order',
      cardinality: 'ONE_TO_MANY' as const,
      reverseName: 'order_of_customer',
    };
    await api.createRelationshipType(input);
    await expect(api.createRelationshipType(input)).rejects.toThrow('关系类型已存在');
  });

  it('事件可定义、扩展载荷并发布出记录', async () => {
    const api = createApi();
    await api.createEvent({
      id: 'order_paid', name: '订单支付', triggerObjectType: 'Order', payloadSchema: {},
    });
    const updated = await api.updateEventPayload('order_paid', { paidAmount: 'decimal' });
    expect(updated.payloadSchema).toEqual({ paidAmount: 'decimal' });

    await api.publishEvent('order_paid', { paidAmount: 128 });
    const publications = await api.listEventPublications('order_paid');
    expect(publications).toHaveLength(1);
    expect(publications[0]?.payload).toEqual({ paidAmount: 128 });
  });

  it('发布未定义事件会失败', async () => {
    const api = createApi();
    await expect(api.publishEvent('missing', {})).rejects.toThrow('事件未定义');
  });

  it('规则表达式非法时不覆盖原规则', async () => {
    const api = createApi();
    const before = (await api.listRules())[0];
    await expect(api.updateRule('credit-risk-rule', 'overdueDays >')).rejects.toThrow();

    const after = (await api.listRules())[0];
    expect(after?.expression).toBe(before?.expression);
  });

  it('动作可触发并返回幂等键', async () => {
    const api = createApi();
    const result = await api.executeAction('CreateFollowUp', 'key-1');
    expect(result.idempotencyKey).toBe('key-1');
  });

  it('图视图由对象类型与关系类型共同构成', async () => {
    const api = createApi();
    await api.createRelationshipType({
      id: 'customer_to_order',
      sourceObjectType: 'Customer',
      targetObjectType: 'Order',
      cardinality: 'ONE_TO_MANY',
      reverseName: 'order_of_customer',
    });
    const graph = await api.relationshipGraph();
    expect(graph.nodes).toEqual(['Customer', 'Order']);
    expect(graph.edges[0]?.source).toBe('Customer');
  });

  it('删除不存在的属性会失败', async () => {
    const api = createApi();
    await expect(api.deleteProperty('Customer', 'missing')).rejects.toThrow('属性不存在');
  });
});
