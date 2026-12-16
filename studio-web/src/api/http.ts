import type {
  ObjectTypeDefinition,
  PublishPreview,
  ValidationIssue,
} from './types';
import type { ModelApi } from './client';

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
    return `${this.baseUrl}/api/model${path}?${query}`;
  }

  /** 统一处理响应：非 2xx 直接抛出，避免界面静默显示空数据。 */
  private async request<T>(path: string, init?: RequestInit): Promise<T> {
    const response = await this.fetchImpl(this.url(path), init);
    if (!response.ok) {
      throw new Error(`请求失败 ${response.status}: ${path}`);
    }
    const text = await response.text();
    return (text === '' ? null : JSON.parse(text)) as T;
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
}
