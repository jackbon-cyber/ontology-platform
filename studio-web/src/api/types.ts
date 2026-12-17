/** 由 OpenAPI 生成的 API 类型（V1.0 手写同构定义，后续替换为生成脚本输出）。 */

/** 模型校验错误。 */
export interface ValidationIssue {
  path: string;
  message: string;
  severity: 'ERROR' | 'WARNING';
}

/** 模型差异项。 */
export interface ModelChange {
  path: string;
  description: string;
  compatibility: 'COMPATIBLE' | 'NEEDS_MANUAL_FIX';
}

/** 影响项。 */
export interface ImpactItem {
  kind: 'AGENT' | 'ACTION' | 'RULE' | 'MAPPING' | 'QUERY';
  name: string;
  compatibility: 'COMPATIBLE' | 'NEEDS_MANUAL_FIX';
}

/** 发布预览。 */
export interface PublishPreview {
  changes: ModelChange[];
  impacts: ImpactItem[];
}

/** 属性定义。 */
export interface PropertyDefinition {
  name: string;
  type: string;
  required: boolean;
  description?: string;
}

/** 对象类型定义。 */
export interface ObjectTypeDefinition {
  id: string;
  name: string;
  properties: PropertyDefinition[];
}

/** 关系类型定义（模型层的边）。 */
export interface RelationshipType {
  id: string;
  sourceObjectType: string;
  targetObjectType: string;
  cardinality: 'ONE_TO_ONE' | 'ONE_TO_MANY' | 'MANY_TO_ONE' | 'MANY_TO_MANY';
  reverseName: string;
}

/** 关系实例（两个具体对象之间的边）。 */
export interface RelationshipInstance {
  id: string;
  relationshipType: string;
  fromObjectId: string;
  fromObjectType: string;
  toObjectId: string;
  toObjectType: string;
}

/** 事件定义。 */
export interface EventDefinition {
  id: string;
  name: string;
  triggerObjectType: string;
  payloadSchema: Record<string, string>;
}

/** 事件发布记录。 */
export interface EventPublication {
  eventId: string;
  payload: Record<string, unknown>;
  publishedAt: string;
}

/** 规则摘要。 */
export interface RuleSummary {
  name: string;
  version: string;
  expression: string;
  output: string;
}

/** 动作摘要。 */
export interface ActionSummary {
  id: string;
  name: string;
  target: string;
}

/** 图视图的节点与边。 */
export interface ModelGraph {
  nodes: string[];
  edges: { id: string; source: string; target: string; label: string }[];
}

/** 对象实例。 */
export interface ObjectInstanceView {
  id: string;
  objectType: string;
  properties: Record<string, unknown>;
  version: number;
}
