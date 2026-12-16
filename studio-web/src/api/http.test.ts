import { describe, expect, it, vi } from 'vitest';
import { HttpModelApi } from './http';

/** 构造一个返回固定响应体的假 fetch，并记录调用地址。 */
function fakeFetch(body: string, status = 200) {
  const calls: string[] = [];
  const impl = (async (input: RequestInfo | URL) => {
    calls.push(String(input));
    return new Response(body, { status });
  }) as typeof fetch;
  return { impl, calls };
}

describe('HttpModelApi 对接真实后端契约', () => {
  it('列表请求带 workspace 参数并解析返回体', async () => {
    const { impl, calls } = fakeFetch('[{"id":"Customer","name":"客户"}]');
    const api = new HttpModelApi('http://127.0.0.1:18080', 'ws-a', impl);

    await expect(api.listObjectTypes()).resolves.toEqual([{ id: 'Customer', name: '客户' }]);
    expect(calls[0]).toBe('http://127.0.0.1:18080/api/model/object-types?workspace=ws-a');
  });

  it('空响应体解析为 null（后端对未知对象返回 200 空体）', async () => {
    const { impl } = fakeFetch('');
    const api = new HttpModelApi('http://127.0.0.1:18080', 'ws-a', impl);

    await expect(api.getObjectType('Unknown')).resolves.toBeNull();
  });

  it('非 2xx 抛出错误而不是静默返回空数据', async () => {
    const { impl } = fakeFetch('boom', 500);
    const api = new HttpModelApi('http://127.0.0.1:18080', 'ws-a', impl);

    await expect(api.validate()).rejects.toThrow('请求失败 500');
  });

  it('默认 fetch 已绑定全局对象，可直接调用（回归：Illegal invocation）', async () => {
    // 浏览器中未绑定的 fetch 以类字段方式调用会抛 Illegal invocation；
    // 默认 fetch 在构造时绑定，所以必须先打桩再构造。
    const spy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response('[]', { status: 200 }),
    );
    const api = new HttpModelApi('http://127.0.0.1:18080', 'ws-a');

    await expect(api.listObjectTypes()).resolves.toEqual([]);
    expect(spy).toHaveBeenCalled();
    spy.mockRestore();
  });
});
