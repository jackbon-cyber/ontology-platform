import { useCallback, useEffect, useState } from 'react';
import { Alert, Button, Input, List, Space, Tag, Typography } from 'antd';
import type { ModelApi } from '../api/client';
import type { EventDefinition, EventPublication } from '../api/types';

const { Text, Title } = Typography;

/** 事件面板 Props。 */
interface EventPanelProps {
  api: ModelApi;
  objectTypes: { id: string; name: string }[];
}

/**
 * 事件面板：定义事件、编辑载荷 Schema、发布并查看发布记录。
 *
 * <p>发布记录单独展示：定义只说明「有哪些事件」，
 * 记录才说明「真的发生过什么」，两者混在一起会让人误判系统状态。
 */
export function EventPanel({ api, objectTypes }: EventPanelProps) {
  const [events, setEvents] = useState<EventDefinition[]>([]);
  const [selected, setSelected] = useState<string | null>(null);
  const [publications, setPublications] = useState<EventPublication[]>([]);
  const [name, setName] = useState('');
  const [trigger, setTrigger] = useState<string | undefined>(objectTypes[0]?.id);
  const [field, setField] = useState('');
  const [fieldType, setFieldType] = useState('string');
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(() => {
    if (!api.listEvents) {
      return;
    }
    void api.listEvents().then(setEvents).catch(
      (cause: unknown) => setError(cause instanceof Error ? cause.message : String(cause)),
    );
  }, [api]);

  useEffect(reload, [reload]);

  useEffect(() => {
    if (!selected || !api.listEventPublications) {
      setPublications([]);
      return;
    }
    void api.listEventPublications(selected).then(setPublications);
  }, [api, selected]);

  if (!api.listEvents || !api.createEvent) {
    return <Text type="secondary">当前后端不支持事件建模</Text>;
  }

  const run = async (operation: () => Promise<unknown>) => {
    setError(null);
    try {
      await operation();
      reload();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  };

  const create = () => run(async () => {
    await api.createEvent!({
      id: name.trim(),
      name: name.trim(),
      triggerObjectType: trigger ?? '',
      payloadSchema: {},
    });
    setName('');
  });

  return (
    <div data-testid="event-panel">
      <Title level={5}>事件</Title>
      {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 8 }} />}
      <List
        size="small"
        dataSource={events}
        locale={{ emptyText: '尚未定义事件' }}
        renderItem={(event) => (
          <List.Item
            key={event.id}
            onClick={() => setSelected(event.id)}
            style={{ cursor: 'pointer', background: selected === event.id ? '#e6f4ff' : undefined }}
          >
            <Space wrap>
              <Text code>{event.id}</Text>
              <Tag color="purple">{event.triggerObjectType}</Tag>
              <Text type="secondary">
                {Object.entries(event.payloadSchema).map(([key, value]) => `${key}:${value}`).join(', ')
                  || '无载荷字段'}
              </Text>
            </Space>
          </List.Item>
        )}
      />
      <Space style={{ marginTop: 12 }} wrap>
        <Input
          aria-label="事件名"
          placeholder="事件名"
          value={name}
          onChange={(event) => setName(event.target.value)}
          style={{ width: 150 }}
        />
        <Input
          aria-label="触发对象类型"
          placeholder="触发对象类型"
          value={trigger}
          onChange={(event) => setTrigger(event.target.value)}
          style={{ width: 150 }}
        />
        <Button type="primary" onClick={create} disabled={!name.trim()}>
          新增事件
        </Button>
      </Space>

      {selected && (
        <div style={{ marginTop: 16 }}>
          <Title level={5}>载荷字段 · {selected}</Title>
          <Space wrap>
            <Input
              aria-label="字段名"
              placeholder="字段名"
              value={field}
              onChange={(event) => setField(event.target.value)}
              style={{ width: 130 }}
            />
            <Input
              aria-label="字段类型"
              placeholder="类型"
              value={fieldType}
              onChange={(event) => setFieldType(event.target.value)}
              style={{ width: 110 }}
            />
            <Button
              onClick={() => run(async () => {
                await api.updateEventPayload!(selected, { [field]: fieldType });
                setField('');
              })}
              disabled={!field.trim()}
            >
              保存字段
            </Button>
            <Button onClick={() => run(() => api.publishEvent!(selected, { probe: true }))}>
              发布一次
            </Button>
          </Space>

          <Title level={5} style={{ marginTop: 12 }}>发布记录</Title>
          <List
            size="small"
            dataSource={publications}
            locale={{ emptyText: '暂无发布记录' }}
            renderItem={(publication) => (
              <List.Item key={`${publication.eventId}-${publication.publishedAt}`}>
                <Text type="secondary">{publication.publishedAt}</Text>
                <Text code>{JSON.stringify(publication.payload)}</Text>
              </List.Item>
            )}
          />
        </div>
      )}
    </div>
  );
}
