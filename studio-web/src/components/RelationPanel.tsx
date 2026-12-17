import { useCallback, useEffect, useState } from 'react';
import { Alert, Button, List, Select, Space, Tag, Typography } from 'antd';
import type { ModelApi } from '../api/client';
import type { RelationshipType } from '../api/types';

const { Text, Title } = Typography;

/** 关系面板 Props。 */
interface RelationPanelProps {
  api: ModelApi;
  objectTypes: { id: string; name: string }[];
}

/**
 * 关系建模面板：定义对象类型之间的关系。
 *
 * <p>反向名冲突由后端返回 409，这里展示后端消息而不是自行猜测，
 * 保证界面的判断与真正生效的规则一致。
 */
export function RelationPanel({ api, objectTypes }: RelationPanelProps) {
  const [relations, setRelations] = useState<RelationshipType[]>([]);
  const [source, setSource] = useState<string | undefined>(objectTypes[0]?.id);
  const [target, setTarget] = useState<string | undefined>(objectTypes[1]?.id);
  const [cardinality, setCardinality] = useState<RelationshipType['cardinality']>('ONE_TO_MANY');
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(() => {
    if (!api.listRelationshipTypes) {
      return;
    }
    void api.listRelationshipTypes().then(setRelations).catch(
      (cause: unknown) => setError(cause instanceof Error ? cause.message : String(cause)),
    );
  }, [api]);

  useEffect(reload, [reload]);

  if (!api.listRelationshipTypes || !api.createRelationshipType) {
    return <Text type="secondary">当前后端不支持关系建模</Text>;
  }

  const create = async () => {
    if (!source || !target) {
      return;
    }
    setError(null);
    const id = `${source.toLowerCase()}_to_${target.toLowerCase()}`;
    try {
      await api.createRelationshipType!({
        id,
        sourceObjectType: source,
        targetObjectType: target,
        cardinality,
        reverseName: `${target.toLowerCase()}_of_${source.toLowerCase()}`,
      });
      reload();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  };

  const remove = async (id: string) => {
    setError(null);
    try {
      await api.deleteRelationshipType?.(id);
      reload();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  };

  return (
    <div data-testid="relation-panel">
      <Title level={5}>关系</Title>
      {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 8 }} />}
      <List
        size="small"
        dataSource={relations}
        locale={{ emptyText: '尚未定义关系' }}
        renderItem={(relation) => (
          <List.Item key={relation.id} actions={[<a key="del" onClick={() => remove(relation.id)}>删除</a>]}>
            <Space wrap>
              <Text code>{relation.id}</Text>
              <Tag color="blue">{relation.sourceObjectType}</Tag>
              <Text type="secondary">→</Text>
              <Tag color="green">{relation.targetObjectType}</Tag>
              <Tag>{relation.cardinality}</Tag>
            </Space>
          </List.Item>
        )}
      />
      <Space style={{ marginTop: 12 }} wrap>
        <Select
          aria-label="源对象类型"
          value={source}
          onChange={setSource}
          options={objectTypes.map((item) => ({ value: item.id, label: item.name }))}
          style={{ width: 130 }}
          placeholder="源"
        />
        <Select
          aria-label="目标对象类型"
          value={target}
          onChange={setTarget}
          options={objectTypes.map((item) => ({ value: item.id, label: item.name }))}
          style={{ width: 130 }}
          placeholder="目标"
        />
        <Select
          aria-label="基数"
          value={cardinality}
          onChange={setCardinality}
          options={[
            { value: 'ONE_TO_ONE', label: '一对一' },
            { value: 'ONE_TO_MANY', label: '一对多' },
            { value: 'MANY_TO_ONE', label: '多对一' },
            { value: 'MANY_TO_MANY', label: '多对多' },
          ]}
          style={{ width: 110 }}
        />
        <Button type="primary" onClick={create} disabled={!source || !target}>
          新增关系
        </Button>
      </Space>
    </div>
  );
}
