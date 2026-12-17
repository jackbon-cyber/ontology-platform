import type {
  ActionSummary,
  EventDefinition,
  EventPublication,
  ModelGraph,
  ObjectInstanceView,
  ObjectTypeDefinition,
  PublishPreview,
  RelationshipInstance,
  RelationshipType,
  RuleSummary,
  ValidationIssue,
} from './types';
import type { ModelApi } from './client';

/** 写操作统一携带的调用者身份。 */
const ACTOR_HEADERS = {
  'X-Actor-Id': 'studio-user',
  'X-Actor-Role': 'editor',
};

/**
 * 真实后端实现：通过 REST 调用 platform-app 的 /api/model 端点。
 *
 * <p>为什么与 {@link InMemoryModelApi} 实现同一个接口：Studio 组件只依赖
 * {@link ModelApi}，切换数据来源不需要改任何组件代码。
 */
export class HttpModelApi implements ModelApi {
  /** 已绑定的 fetch：浏览器要求 fetch 以 window 为 this 调用，直接存引用会 Illegal invocation。 */
  private readonly fetchImpl: typeof fetch;

  constructor(
    private readonly baseUrl: string,
    private readonly workspace: string,
    fetchImpl: typeof fetch = fetch.bind(globalThis),
  ) {
    this.fetchImpl = fetchImpl;
  }

  /** 拼出带 workspace 查询参数的完整地址。 */
  private url(path: string): string {
    const query = `workspace=${encodeURIComponent(this.workspace)}`;
    // 路径已带查询串时必须用 & 连接，否则会出现两个 ?，参数被吞进前一个值里。
    const separator = path.includes('?') ? '&' : '?';
    return `${this.baseUrl}/api/model${path}${separator}${query}`;
  }

  /** 统一处理响应：非 2xx 直接抛出，并把后端 message 带出来，避免界面只显示状态码。 */
  private async request<T>(path: string, init?: RequestInit): Promise<T> {
    const response = await this.fetchImpl(this.url(path), init);
    if (!response.ok) {
      const detail = await response.text();
      let message = `请求失败 ${response.status}: ${path}`;
      try {
        const parsed = JSON.parse(detail) as { message?: string };
        if (parsed.message) {
          message = parsed.message;
        }
      } catch {
        // 非 JSON 错误体：保留状态码与路径即可。
      }
      throw new Error(message);
    }
    const text = await response.text();
    return (text === '' ? null : JSON.parse(text)) as T;
  }

  /** 写请求：JSON 体 + 调用者身份。 */
  private write<T>(path: string, method: string, body?: unknown): Promise<T> {
    return this.request<T>(path, {
      method,
      headers: { 'Content-Type': 'application/json', ...ACTOR_HEADERS },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  }

  async listObjectTypes(): Promise<{ id: string; name: string }[]> {
    return this.request<{ id: string; name: string }[]>('/object-types');
  }

  async getObjectType(id: string): Promise<ObjectTypeDefinition | null> {
    return this.request<ObjectTypeDefinition | null>(
      `/object-types/${encodeURIComponent(id)}`,
    );
  }

  async validate(): Promise<ValidationIssue[]> {
    return this.request<ValidationIssue[]>('/validation');
  }

  async previewPublish(): Promise<PublishPreview> {
    return this.request<PublishPreview>('/publish-preview');
  }

  async listRelationshipTypes(): Promise<RelationshipType[]> {
    return this.request<RelationshipType[]>('/relationship-types');
  }

  async createRelationshipType(
    input: Omit<RelationshipType, 'id'> & { id: string },
  ): Promise<RelationshipType> {
    return this.write<RelationshipType>('/relationship-types', 'POST', input);
  }

  async deleteRelationshipType(id: string): Promise<void> {
    await this.write<null>(`/relationship-types/${encodeURIComponent(id)}`, 'DELETE');
  }

  async listEvents(): Promise<EventDefinition[]> {
    return this.request<EventDefinition[]>('/events');
  }

  async createEvent(input: EventDefinition): Promise<EventDefinition> {
    return this.write<EventDefinition>('/events', 'POST', input);
  }

  async updateEventPayload(id: string, schema: Record<string, string>): Promise<EventDefinition> {
    return this.write<EventDefinition>(
      `/events/${encodeURIComponent(id)}/payload`, 'PUT', schema,
    );
  }

  async publishEvent(id: string, payload: Record<string, unknown>): Promise<EventPublication> {
    return this.write<EventPublication>(
      `/events/${encodeURIComponent(id)}/publish`, 'POST', payload,
    );
  }

  async listEventPublications(id: string): Promise<EventPublication[]> {
    return this.request<EventPublication[]>(
      `/events/${encodeURIComponent(id)}/publications`,
    );
  }

  async listRules(): Promise<RuleSummary[]> {
    return this.request<RuleSummary[]>('/rules');
  }

  async updateRule(name: string, expression: string): Promise<RuleSummary> {
    return this.write<RuleSummary>(`/rules/${encodeURIComponent(name)}`, 'PUT', { expression });
  }

  async listActions(): Promise<ActionSummary[]> {
    return this.request<ActionSummary[]>('/actions');
  }

  async executeAction(id: string, idempotencyKey: string): Promise<Record<string, unknown>> {
    return this.write<Record<string, unknown>>(
      `/actions/${encodeURIComponent(id)}/execute`, 'POST', { idempotency_key: idempotencyKey },
    );
  }

  async relationshipGraph(): Promise<ModelGraph> {
    return this.request<ModelGraph>('/relationship-graph');
  }

  async addProperty(objectTypeId: string, name: string, type: string): Promise<void> {
    await this.write<unknown>(
      `/object-types/${encodeURIComponent(objectTypeId)}/properties`, 'POST', { name, type },
    );
  }

  async updatePropertyType(objectTypeId: string, name: string, type: string): Promise<void> {
    await this.write<unknown>(
      `/object-types/${encodeURIComponent(objectTypeId)}/properties/${encodeURIComponent(name)}`,
      'PUT', { type },
    );
  }

  async deleteProperty(objectTypeId: string, name: string): Promise<void> {
    await this.write<unknown>(
      `/object-types/${encodeURIComponent(objectTypeId)}/properties/${encodeURIComponent(name)}`,
      'DELETE',
    );
  }

  async listInstances(objectTypeId: string): Promise<ObjectInstanceView[]> {
    return this.request<ObjectInstanceView[]>(
      `/object-types/${encodeURIComponent(objectTypeId)}/instances`,
    );
  }

  async listRelationshipsOf(objectId: string): Promise<RelationshipInstance[]> {
    return this.request<RelationshipInstance[]>(
      `/relationship-instances?objectId=${encodeURIComponent(objectId)}`,
    );
  }
}
