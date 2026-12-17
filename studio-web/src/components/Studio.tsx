import { useCallback, useEffect, useState } from 'react';
import { Descriptions, Empty, Layout, List, Modal, Table, Tabs, Tag, Typography } from 'antd';
import type { ImpactItem, ModelChange, ObjectTypeDefinition, ValidationIssue } from '../api/types';
import type { ModelApi } from '../api/client';
import { ObjectTypePanel } from './ObjectTypePanel';
import { PropertyPanel } from './PropertyPanel';
import { RelationPanel } from './RelationPanel';
import { GraphView } from './GraphView';
import { EventPanel } from './EventPanel';
import { RuleActionPanel } from './RuleActionPanel';
import { InstancePanel } from './InstancePanel';
import { ValidationPanel } from './ValidationPanel';

const { Sider, Content } = Layout;
const { Title } = Typography;

/** 三栏工作台 Props。 */
interface StudioProps {
  api: ModelApi;
}

/**
 * 三栏建模工作台：只负责布局与状态编排。
 *
 * <p>每块渲染细节都在独立面板组件里：
 * 左栏 {@link ObjectTypePanel}、右栏 {@link ValidationPanel}、
 * 中栏标签页各自独立，便于单独测试与替换。
 */
export function Studio({ api }: StudioProps) {
  const [objects, setObjects] = useState<{ id: string; name: string }[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [detail, setDetail] = useState<ObjectTypeDefinition | null>(null);
  const [issues, setIssues] = useState<ValidationIssue[]>([]);
  const [preview, setPreview] = useState<{ changes: ModelChange[]; impacts: ImpactItem[] } | null>(
    null,
  );
  const [highlightPath, setHighlightPath] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const reloadObjects = useCallback(() => {
    setError(null);
    void api.listObjectTypes()
      .then(setObjects)
      .catch((cause: unknown) =>
        setError(cause instanceof Error ? cause.message : String(cause)));
    void api.validate().then(setIssues).catch(() => setIssues([]));
  }, [api]);

  useEffect(reloadObjects, [reloadObjects]);

  const reloadDetail = useCallback(() => {
    if (!selectedId) {
      setDetail(null);
      return;
    }
    void api.getObjectType(selectedId).then(setDetail).catch(
      (cause: unknown) => setError(cause instanceof Error ? cause.message : String(cause)),
    );
  }, [api, selectedId]);

  useEffect(reloadDetail, [reloadDetail]);

  const openPreview = useCallback(() => {
    void api.previewPublish().then(setPreview);
  }, [api]);

  const jumpToIssue = (issue: ValidationIssue) => {
    setSelectedId(issue.path.split('.')[0]);
    setHighlightPath(issue.path);
  };

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider width={240} theme="light">
        <ObjectTypePanel
          objects={objects}
          selectedId={selectedId}
          onSelect={setSelectedId}
          error={error}
          onRetry={reloadObjects}
        />
      </Sider>

      <Content style={{ padding: 24, background: '#fff' }}>
        <Title level={4}>模型聚焦</Title>
        {detail ? (
          <Descriptions bordered column={1} size="small" style={{ marginBottom: 16 }}>
            <Descriptions.Item label="标识">{detail.id}</Descriptions.Item>
            <Descriptions.Item label="名称">{detail.name}</Descriptions.Item>
            <Descriptions.Item label="属性数">{detail.properties.length}</Descriptions.Item>
          </Descriptions>
        ) : (
          <Empty description="请选择对象类型" style={{ marginBottom: 16 }} />
        )}

        <Tabs
          defaultActiveKey="object"
          items={[
            {
              key: 'object',
              label: '对象与属性',
              children: <PropertyPanel api={api} objectType={detail} onChanged={reloadDetail} />,
            },
            {
              key: 'relation',
              label: '关系',
              children: <RelationPanel api={api} objectTypes={objects} />,
            },
            {
              key: 'graph',
              label: '关系图',
              children: <GraphView api={api} />,
            },
            {
              key: 'event',
              label: '事件',
              children: <EventPanel api={api} objectTypes={objects} />,
            },
            {
              key: 'rule',
              label: '规则与动作',
              children: <RuleActionPanel api={api} />,
            },
            {
              key: 'instance',
              label: '实例浏览',
              children: <InstancePanel api={api} objectTypes={objects} />,
            },
          ]}
        />
      </Content>

      <Sider width={360} theme="light">
        <ValidationPanel issues={issues} onJump={jumpToIssue} onPreview={openPreview} />
      </Sider>

      <Modal
        open={preview !== null}
        title="发布确认：变更与影响"
        onCancel={() => setPreview(null)}
        onOk={() => setPreview(null)}
        okText="确认进入审批"
      >
        {preview && (
          <>
            <Title level={5}>变更摘要</Title>
            <Table
              size="small"
              rowKey="path"
              dataSource={preview.changes}
              pagination={false}
              columns={[
                { title: '路径', dataIndex: 'path', key: 'path' },
                { title: '说明', dataIndex: 'description', key: 'description' },
                {
                  title: '兼容性',
                  dataIndex: 'compatibility',
                  key: 'compatibility',
                  render: (value: string) => (
                    <Tag color={value === 'COMPATIBLE' ? 'green' : 'red'}>{value}</Tag>
                  ),
                },
              ]}
            />
            <Title level={5} style={{ marginTop: 16 }}>
              受影响清单
            </Title>
            <List
              size="small"
              dataSource={preview.impacts}
              renderItem={(item) => (
                <List.Item key={`${item.kind}-${item.name}`}>
                  {item.kind}: {item.name}
                </List.Item>
              )}
            />
          </>
        )}
      </Modal>
      {highlightPath && (
        <div data-testid="highlight" style={{ display: 'none' }}>
          {highlightPath}
        </div>
      )}
    </Layout>
  );
}
