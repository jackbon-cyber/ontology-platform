import { useState } from 'react';
import { Alert, Button, Input, List, Popconfirm, Space, Tag, Typography } from 'antd';
import type { ModelApi } from '../api/client';
import type { ObjectTypeDefinition } from '../api/types';

const { Text, Title } = Typography;

/** 属性面板 Props。 */
interface PropertyPanelProps {
  api: ModelApi;
  objectType: ObjectTypeDefinition | null;
  /** 属性变更后通知外层刷新详情。 */
  onChanged: () => void;
}

/**
 * 属性编辑面板：新增、改类型、删除。
 *
 * <p>删除被规则或智能体引用的属性时后端返回 409，这里把冲突原因原样展示，
 * 而不是笼统的「删除失败」——否则用户不知道要先改哪条规则。
 */
export function PropertyPanel({ api, objectType, onChanged }: PropertyPanelProps) {
  const [name, setName] = useState('');
  const [type, setType] = useState('string');
  const [error, setError] = useState<string | null>(null);

  if (!objectType) {
    return <Text type="secondary">请选择对象类型</Text>;
  }

  const editable = Boolean(api.addProperty && api.deleteProperty);
  const run = async (operation: () => Promise<void>) => {
    setError(null);
    try {
      await operation();
      onChanged();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  };

  return (
    <div data-testid="property-panel">
      <Title level={5}>属性</Title>
      {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 8 }} />}
      <List
        size="small"
        dataSource={objectType.properties}
        renderItem={(property) => (
          <List.Item
            key={property.name}
            actions={editable ? [
              <Popconfirm
                key="delete"
                title={`删除属性 ${property.name}？`}
                onConfirm={() => run(() => api.deleteProperty!(objectType.id, property.name))}
              >
                <a>删除</a>
              </Popconfirm>,
            ] : undefined}
          >
            <Space>
              <Text code>{property.name}</Text>
              <Tag>{property.type}</Tag>
            </Space>
          </List.Item>
        )}
      />
      {editable && (
        <Space style={{ marginTop: 12 }} wrap>
          <Input
            placeholder="属性名"
            aria-label="属性名"
            value={name}
            onChange={(event) => setName(event.target.value)}
            style={{ width: 130 }}
          />
          <Input
            placeholder="类型"
            aria-label="属性类型"
            value={type}
            onChange={(event) => setType(event.target.value)}
            style={{ width: 110 }}
          />
          <Button
            type="primary"
            onClick={() => run(async () => {
              await api.addProperty!(objectType.id, name, type);
              setName('');
            })}
            disabled={!name.trim()}
          >
            新增属性
          </Button>
        </Space>
      )}
    </div>
  );
}
