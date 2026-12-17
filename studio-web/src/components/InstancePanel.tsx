import { useCallback, useEffect, useState } from 'react';
import { Alert, Empty, List, Space, Tag, Typography } from 'antd';
import type { ModelApi } from '../api/client';
import type { ObjectInstanceView, RelationshipInstance } from '../api/types';

const { Text, Title } = Typography;

/**
 * 实例浏览面板：按对象类型列实例、看详情、沿关系跳转。
 *
 * <p>为什么与模型面板分开：模型回答「有哪些类型」，实例回答「现在有哪些数据」。
 * 混在一个列表里会让人把定义误当成数据。
 */
export function InstancePanel({ api, objectTypes }: {
  api: ModelApi;
  objectTypes: { id: string; name: string }[];
}) {
  const [selectedType, setSelectedType] = useState<string | undefined>(objectTypes[0]?.id);
  const [instances, setInstances] = useState<ObjectInstanceView[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [relationships, setRelationships] = useState<RelationshipInstance[]>([]);
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(() => {
    if (!api.listInstances || !selectedType) {
      setInstances([]);
      return;
    }
    setError(null);
    void api.listInstances(selectedType).then(setInstances).catch(
      (cause: unknown) => setError(cause instanceof Error ? cause.message : String(cause)),
    );
  }, [api, selectedType]);

  useEffect(reload, [reload]);

  useEffect(() => {
    if (!selectedId || !api.listRelationshipsOf) {
      setRelationships([]);
      return;
    }
    void api.listRelationshipsOf(selectedId).then(setRelationships);
  }, [api, selectedId]);

  if (!api.listInstances) {
    return <Text type="secondary">当前后端不支持实例浏览</Text>;
  }

  const detail = instances.find((item) => item.id === selectedId) ?? null;

  return (
    <div data-testid="instance-panel">
      <Title level={5}>实例浏览</Title>
      {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 8 }} />}
      <Space wrap style={{ marginBottom: 12 }}>
        {objectTypes.map((item) => (
          <Tag.CheckableTag
            key={item.id}
            checked={selectedType === item.id}
            onChange={() => {
              setSelectedType(item.id);
              setSelectedId(null);
            }}
          >
            {item.name}
          </Tag.CheckableTag>
        ))}
      </Space>

      <List
        size="small"
        dataSource={instances}
        locale={{ emptyText: '该类型暂无实例' }}
        renderItem={(instance) => (
          <List.Item
            key={instance.id}
            onClick={() => setSelectedId(instance.id)}
            style={{ cursor: 'pointer', background: selectedId === instance.id ? '#e6f4ff' : undefined }}
          >
            <Space wrap>
              <Text code>{instance.id}</Text>
              <Tag>v{instance.version}</Tag>
            </Space>
          </List.Item>
        )}
      />

      {detail && (
        <div style={{ marginTop: 16 }}>
          <Title level={5}>详情 · {detail.id}</Title>
          <List
            size="small"
            dataSource={Object.entries(detail.properties)}
            locale={{ emptyText: '无属性值' }}
            renderItem={([key, value]) => (
              <List.Item key={key}>
                <Text code>{key}</Text>
                <Text>{String(value)}</Text>
              </List.Item>
            )}
          />

          <Title level={5} style={{ marginTop: 12 }}>关系</Title>
          {relationships.length === 0 ? (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无关系" />
          ) : (
            <List
              size="small"
              dataSource={relationships}
              renderItem={(relationship) => (
                <List.Item
                  key={relationship.id}
                  actions={[
                    <a key="jump" onClick={() => setSelectedId(relationship.toObjectId)}>
                      跳转
                    </a>,
                  ]}
                >
                  <Text code>{relationship.relationshipType}</Text>
                  <Text type="secondary">
                    {relationship.fromObjectId} → {relationship.toObjectId}
                  </Text>
                </List.Item>
              )}
            />
          )}
        </div>
      )}
    </div>
  );
}
