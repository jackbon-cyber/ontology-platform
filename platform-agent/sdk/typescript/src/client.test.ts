import { describe, expect, it } from 'vitest';
import { OntologyClient, type SdkRequest, type SdkResponse, type Transport } from './client';

class RecordingTransport implements Transport {
  requests: SdkRequest[] = [];

  send<T>(): SdkResponse<T> {
    return { status: 200, body: { ok: true } as T };
  }

  record(request: SdkRequest): void {
    this.requests.push(request);
  }
}

describe('TypeScript SDK', () => {
  it('与 REST 语义一致：构建上下文只转发', () => {
    const transport = new RecordingTransport();
    const client = new OntologyClient('https://api.example.com/', {
      send: (request) => {
        transport.record(request);
        return transport.send();
      },
    });

    const response = client.buildContext('查询客户', 'ws-a');

    expect(response.status).toBe(200);
    expect(transport.requests[0]?.path).toBe('/context/build');
    expect(transport.requests[0]?.payload).toEqual({ task: '查询客户', workspace_id: 'ws-a' });
  });

  it('执行动作保留幂等键', () => {
    const transport = new RecordingTransport();
    const client = new OntologyClient('https://api.example.com', {
      send: (request) => {
        transport.record(request);
        return transport.send();
      },
    });

    client.executeAction('create_order', 'idem-1');

    expect(transport.requests[0]?.payload).toMatchObject({ idempotency_key: 'idem-1' });
  });
});
