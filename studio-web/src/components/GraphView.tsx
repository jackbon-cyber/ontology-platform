import { useCallback, useEffect, useMemo, useState } from 'react';
import { Background, Controls, ReactFlow, type Edge, type Node } from '@xyflow/react';
import '@xyflow/react/dist/style.css';
import { Alert, Empty, Typography } from 'antd';
import type { ModelApi } from '../api/client';
import type { ModelGraph } from '../api/types';

const { Text, Title } = Typography;

/** 图视图 Props。 */
interface GraphViewProps {
  api: ModelApi;
}

/** 节点水平间距与垂直间距；节点数量少时单列排布即可读。 */
const COLUMN_WIDTH = 220;
const ROW_HEIGHT = 110;

/**
 * 模型级关系图：把对象类型画成节点、关系类型画成有向边。
 *
 * <p>为什么是模型级而不是实例级：实例数量无上限，全量画出来既慢又无信息量；
 * 模型级图回答的是「这个本体长什么样」。
 */
export function GraphView({ api }: GraphViewProps) {
  const [graph, setGraph] = useState<ModelGraph | null>(null);
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(() => {
    if (!api.relationshipGraph) {
      return;
    }
    setError(null);
    void api.relationshipGraph().then(setGraph).catch(
      (cause: unknown) => setError(cause instanceof Error ? cause.message : String(cause)),
    );
  }, [api]);

  useEffect(reload, [reload]);

  const nodes: Node[] = useMemo(() => {
    if (!graph) {
      return [];
    }
    return graph.nodes.map((id, index) => ({
      id,
      data: { label: id },
      position: { x: (index % 3) * COLUMN_WIDTH, y: Math.floor(index / 3) * ROW_HEIGHT },
      style: { padding: 8, borderRadius: 6, border: '1px solid #91caff', background: '#e6f4ff' },
    }));
  }, [graph]);

  const edges: Edge[] = useMemo(() => {
    if (!graph) {
      return [];
    }
    return graph.edges.map((edge) => ({
      id: edge.id,
      source: edge.source,
      target: edge.target,
      label: edge.label,
      animated: false,
      markerEnd: { type: 'arrowclosed' as never },
    }));
  }, [graph]);

  if (!api.relationshipGraph) {
    return <Text type="secondary">当前后端不支持图视图</Text>;
  }

  return (
    <div data-testid="graph-view" style={{ height: 320 }}>
      <Title level={5}>关系图</Title>
      {error && <Alert type="error" showIcon message={error} />}
      {nodes.length === 0 ? (
        <Empty description="还没有对象类型" />
      ) : (
        <div style={{ height: 280, border: '1px solid #f0f0f0', borderRadius: 6 }}>
          <ReactFlow
            nodes={nodes}
            edges={edges}
            fitView
            nodesDraggable={false}
            nodesConnectable={false}
            elementsSelectable={false}
            proOptions={{ hideAttribution: true }}
          >
            <Background />
            <Controls showInteractive={false} />
          </ReactFlow>
        </div>
      )}
    </div>
  );
}
