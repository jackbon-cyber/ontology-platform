import { Alert, Button, List, Typography } from 'antd';

const { Title } = Typography;

/** 对象类型列表面板 Props。 */
interface ObjectTypePanelProps {
  objects: { id: string; name: string }[];
  selectedId: string | null;
  onSelect: (id: string) => void;
  error: string | null;
  onRetry: () => void;
}

/**
 * 左栏：对象类型列表。
 *
 * <p>后端不可达时显示错误与重试，而不是空列表：
 * 「没有数据」和「读不到数据」是完全不同的两件事。
 */
export function ObjectTypePanel({
  objects, selectedId, onSelect, error, onRetry,
}: ObjectTypePanelProps) {
  return (
    <div style={{ padding: 16 }}>
      <Title level={5}>对象类型</Title>
      {error && (
        <Alert
          data-testid="backend-error"
          type="error"
          showIcon
          message="后端不可用"
          description={error}
          action={<Button size="small" onClick={onRetry}>重试</Button>}
          style={{ marginBottom: 8 }}
        />
      )}
      <List
        size="small"
        dataSource={objects}
        renderItem={(item) => (
          <List.Item
            key={item.id}
            onClick={() => onSelect(item.id)}
            style={{
              cursor: 'pointer',
              background: selectedId === item.id ? '#e6f4ff' : undefined,
            }}
          >
            {item.name}
          </List.Item>
        )}
      />
    </div>
  );
}
