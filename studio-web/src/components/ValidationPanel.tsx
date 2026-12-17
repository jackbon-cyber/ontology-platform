import { Button, List, Tag, Typography } from 'antd';
import type { ValidationIssue } from '../api/types';

const { Text, Title } = Typography;

/** 校验面板 Props。 */
interface ValidationPanelProps {
  issues: ValidationIssue[];
  onJump: (issue: ValidationIssue) => void;
  onPreview: () => void;
}

/** 右栏：校验结果与发布入口。 */
export function ValidationPanel({ issues, onJump, onPreview }: ValidationPanelProps) {
  return (
    <div style={{ padding: 16 }}>
      <Title level={5}>校验结果</Title>
      {issues.length === 0 ? (
        <Text type="secondary">无校验错误</Text>
      ) : (
        <List
          size="small"
          dataSource={issues}
          renderItem={(issue) => (
            <List.Item key={issue.path}>
              <a onClick={() => onJump(issue)}>
                <Tag color={issue.severity === 'ERROR' ? 'red' : 'gold'}>{issue.severity}</Tag>
                {issue.path}: {issue.message}
              </a>
            </List.Item>
          )}
        />
      )}
      <div style={{ marginTop: 24 }}>
        <Button type="primary" onClick={onPreview}>
          发布确认
        </Button>
      </div>
    </div>
  );
}
