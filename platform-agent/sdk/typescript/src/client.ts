/** Ontology Platform TypeScript SDK：只转发 HTTP，不实现业务语义。 */

export interface SdkRequest {
  method: 'GET' | 'POST';
  path: string;
  payload?: Record<string, unknown>;
}

export interface SdkResponse<T = unknown> {
  status: number;
  body: T;
}

/** 可注入的传输层，便于离线测试。 */
export interface Transport {
  send<T>(request: SdkRequest): SdkResponse<T>;
}

/** 与 REST / MCP 共用同一后端实现的客户端。 */
export class OntologyClient {
  private readonly baseUrl: string;

  constructor(baseUrl: string, private readonly transport: Transport) {
    if (!baseUrl) {
      throw new Error('baseUrl 不能为空');
    }
    this.baseUrl = baseUrl.replace(/\/$/, '');
  }

  /** 构建上下文：语义与 REST POST /context/build 一致。 */
  buildContext(task: string, workspaceId: string): SdkResponse {
    return this.transport.send({
      method: 'POST',
      path: '/context/build',
      payload: { task, workspace_id: workspaceId },
    });
  }

  /** 执行动作：语义与 REST POST /actions/execute 一致。 */
  executeAction(actionId: string, idempotencyKey: string): SdkResponse {
    return this.transport.send({
      method: 'POST',
      path: '/actions/execute',
      payload: { action_id: actionId, idempotency_key: idempotencyKey },
    });
  }
}
