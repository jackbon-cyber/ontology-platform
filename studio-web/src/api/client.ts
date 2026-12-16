import type { ModelChange, PublishPreview, ValidationIssue } from './types';

/**
 * Studio 使用的模型数据接口。
 *
 * <p>后端尚未暴露 REST 端点时由内存桩实现，界面行为与真实 API 一致；
 * 替换实现不需要改任何组件。
 */
export interface ModelApi {
  listObjectTypes(): Promise<{ id: string; name: string }[]>;
  getObjectType(id: string): Promise< import('./types').ObjectTypeDefinition | null>;
  validate(): Promise<ValidationIssue[]>;
  previewPublish(): Promise<PublishPreview>;
}

/** 发布确认。 */
export interface PublishResult {
  approved: boolean;
  version?: string;
}

/** 内存桩：用于离线验证界面与测试。 */
export class InMemoryModelApi implements ModelApi {
  constructor(private readonly objects: import('./types').ObjectTypeDefinition[]) {}

  async listObjectTypes() {
    return this.objects.map((item) => ({ id: item.id, name: item.name }));
  }

  async getObjectType(id: string) {
    return this.objects.find((item) => item.id === id) ?? null;
  }

  async validate(): Promise<ValidationIssue[]> {
    return [];
  }

  async previewPublish(): Promise<PublishPreview> {
    const changes: ModelChange[] = this.objects.flatMap((item) =>
      item.properties.map((property) => ({
        path: `${item.id}.${property.name}`,
        description: `属性 ${property.name} (${property.type})`,
        compatibility: 'COMPATIBLE' as const,
      })),
    );
    return { changes, impacts: [] };
  }
}
