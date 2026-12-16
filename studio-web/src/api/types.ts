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
