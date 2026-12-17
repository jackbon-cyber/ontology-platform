import type {
  ActionSummary,
  EventDefinition,
  EventPublication,
  ModelChange,
  ModelGraph,
  ObjectInstanceView,
  ObjectTypeDefinition,
  PublishPreview,
  RelationshipInstance,
  RelationshipType,
  RuleSummary,
  ValidationIssue,
} from './types';

/**
 * Studio 使用的模型数据接口。
 *
 * <p>后端尚未暴露 REST 端点时由内存桩实现，界面行为与真实 API 一致；
 * 替换实现不需要改任何组件。
 *
 * <p>写方法统一声明为可选：只读后端（或测试桩）可以不实现，
 * 组件据此禁用对应按钮，而不是在点击时才炸。
 */
export interface ModelApi {
  listObjectTypes(): Promise<{ id: string; name: string }[]>;
  getObjectType(id: string): Promise<ObjectTypeDefinition | null>;
  validate(): Promise<ValidationIssue[]>;
  previewPublish(): Promise<PublishPreview>;

  // ---- 关系 ----
  listRelationshipTypes?(): Promise<RelationshipType[]>;
  createRelationshipType?(input: Omit<RelationshipType, 'id'> & { id: string }): Promise<RelationshipType>;
  deleteRelationshipType?(id: string): Promise<void>;

  // ---- 事件 ----
  listEvents?(): Promise<EventDefinition[]>;
  createEvent?(input: EventDefinition): Promise<EventDefinition>;
  updateEventPayload?(id: string, schema: Record<string, string>): Promise<EventDefinition>;
  publishEvent?(id: string, payload: Record<string, unknown>): Promise<EventPublication>;
  listEventPublications?(id: string): Promise<EventPublication[]>;

  // ---- 规则与动作 ----
  listRules?(): Promise<RuleSummary[]>;
  updateRule?(name: string, expression: string): Promise<RuleSummary>;
  listActions?(): Promise<ActionSummary[]>;
  executeAction?(id: string, idempotencyKey: string): Promise<Record<string, unknown>>;

  // ---- 图 ----
  relationshipGraph?(): Promise<ModelGraph>;

  // ---- 属性 ----
  addProperty?(objectTypeId: string, name: string, type: string): Promise<void>;
  updatePropertyType?(objectTypeId: string, name: string, type: string): Promise<void>;
  deleteProperty?(objectTypeId: string, name: string): Promise<void>;

  // ---- 实例 ----
  listInstances?(objectTypeId: string): Promise<ObjectInstanceView[]>;
  listRelationshipsOf?(objectId: string): Promise<RelationshipInstance[]>;
}

/** 发布确认。 */
export interface PublishResult {
  approved: boolean;
  version?: string;
}

/** 内存桩：用于离线验证界面与测试。 */
export class InMemoryModelApi implements ModelApi {
  private relationshipTypes: RelationshipType[] = [];
  private events: EventDefinition[] = [];
  private publications: EventPublication[] = [];
  private rules: RuleSummary[] = [
    { name: 'credit-risk-rule', version: '1', expression: 'overdueDays > 30', output: 'HIGH_RISK' },
  ];

  constructor(private readonly objects: ObjectTypeDefinition[]) {}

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

  async listRelationshipTypes(): Promise<RelationshipType[]> {
    return [...this.relationshipTypes];
  }

  async createRelationshipType(
    input: Omit<RelationshipType, 'id'> & { id: string },
  ): Promise<RelationshipType> {
    if (this.relationshipTypes.some((item) => item.id === input.id)) {
      throw new Error('关系类型已存在');
    }
    const created: RelationshipType = { ...input };
    this.relationshipTypes = [...this.relationshipTypes, created];
    return created;
  }

  async deleteRelationshipType(id: string): Promise<void> {
    this.relationshipTypes = this.relationshipTypes.filter((item) => item.id !== id);
  }

  async listEvents(): Promise<EventDefinition[]> {
    return [...this.events];
  }

  async createEvent(input: EventDefinition): Promise<EventDefinition> {
    if (this.events.some((item) => item.id === input.id)) {
      throw new Error('事件已存在');
    }
    this.events = [...this.events, input];
    return input;
  }

  async updateEventPayload(id: string, schema: Record<string, string>): Promise<EventDefinition> {
    const existing = this.events.find((item) => item.id === id);
    if (!existing) {
      throw new Error('事件不存在');
    }
    const updated = { ...existing, payloadSchema: { ...existing.payloadSchema, ...schema } };
    this.events = this.events.map((item) => (item.id === id ? updated : item));
    return updated;
  }

  async publishEvent(id: string, payload: Record<string, unknown>): Promise<EventPublication> {
    if (!this.events.some((item) => item.id === id)) {
      throw new Error('事件未定义');
    }
    const publication: EventPublication = {
      eventId: id,
      payload,
      publishedAt: new Date().toISOString(),
    };
    this.publications = [...this.publications, publication];
    return publication;
  }

  async listEventPublications(id: string): Promise<EventPublication[]> {
    return this.publications.filter((item) => item.eventId === id);
  }

  async listRules(): Promise<RuleSummary[]> {
    return [...this.rules];
  }

  async updateRule(name: string, expression: string): Promise<RuleSummary> {
    const existing = this.rules.find((item) => item.name === name);
    if (!existing) {
      throw new Error('规则不存在');
    }
    if (!expression.trim() || expression.trim().endsWith('>')) {
      throw new Error('表达式非法');
    }
    const updated = { ...existing, expression };
    this.rules = this.rules.map((item) => (item.name === name ? updated : item));
    return updated;
  }

  async listActions(): Promise<ActionSummary[]> {
    return [{ id: 'CreateFollowUp', name: '创建跟进任务', target: 'Customer' }];
  }

  async executeAction(id: string, idempotencyKey: string): Promise<Record<string, unknown>> {
    return { action: id, status: 'EXECUTED', idempotencyKey };
  }

  async relationshipGraph(): Promise<ModelGraph> {
    return {
      nodes: this.objects.map((item) => item.id),
      edges: this.relationshipTypes.map((item) => ({
        id: item.id,
        source: item.sourceObjectType,
        target: item.targetObjectType,
        label: item.id,
      })),
    };
  }

  async addProperty(objectTypeId: string, name: string, type: string): Promise<void> {
    const target = this.objects.find((item) => item.id === objectTypeId);
    if (!target) {
      throw new Error('对象类型不存在');
    }
    target.properties = [...target.properties, { name, type, required: false }];
  }

  async updatePropertyType(objectTypeId: string, name: string, type: string): Promise<void> {
    const target = this.objects.find((item) => item.id === objectTypeId);
    if (!target || !target.properties.some((item) => item.name === name)) {
      throw new Error('属性不存在');
    }
    target.properties = target.properties.map((item) =>
      item.name === name ? { ...item, type } : item,
    );
  }

  async deleteProperty(objectTypeId: string, name: string): Promise<void> {
    const target = this.objects.find((item) => item.id === objectTypeId);
    if (!target || !target.properties.some((item) => item.name === name)) {
      throw new Error('属性不存在');
    }
    target.properties = target.properties.filter((item) => item.name !== name);
  }

  /** 内存桩里的实例，仅用于界面演示。 */
  private readonly instances: ObjectInstanceView[] = [
    {
      id: 'cust-1',
      objectType: 'Customer',
      properties: { name: '华东制造', creditLevel: 3 },
      version: 1,
    },
  ];

  private readonly relationships: RelationshipInstance[] = [
    {
      id: 'rel-1',
      relationshipType: 'customer_to_order',
      fromObjectId: 'cust-1',
      fromObjectType: 'Customer',
      toObjectId: 'order-1',
      toObjectType: 'Order',
    },
  ];

  async listInstances(objectTypeId: string): Promise<ObjectInstanceView[]> {
    return this.instances.filter((item) => item.objectType === objectTypeId);
  }

  async listRelationshipsOf(objectId: string): Promise<RelationshipInstance[]> {
    return this.relationships.filter(
      (item) => item.fromObjectId === objectId || item.toObjectId === objectId,
    );
  }
}
