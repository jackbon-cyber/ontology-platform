import { useCallback, useEffect, useState } from 'react';
import { Alert, Button, Input, List, Space, Tag, Typography } from 'antd';
import type { ModelApi } from '../api/client';
import type { ActionSummary, RuleSummary } from '../api/types';

const { Text, Title } = Typography;

/**
 * 规则与动作面板。
 *
 * <p>规则编辑采用「显式保存」而不是即时生效：表达式一旦写错，
 * 即时生效会让运行中的判定瞬间失效；显式保存配合后端的语法校验更安全。
 */
export function RuleActionPanel({ api }: { api: ModelApi }) {
  const [rules, setRules] = useState<RuleSummary[]>([]);
  const [actions, setActions] = useState<ActionSummary[]>([]);
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [lastResult, setLastResult] = useState<string | null>(null);

  const reload = useCallback(() => {
    if (api.listRules) {
      void api.listRules().then(setRules).catch(
        (cause: unknown) => setError(cause instanceof Error ? cause.message : String(cause)),
      );
    }
    if (api.listActions) {
      void api.listActions().then(setActions);
    }
  }, [api]);

  useEffect(reload, [reload]);

  if (!api.listRules) {
    return <Text type="secondary">当前后端不支持规则编辑</Text>;
  }

  const save = async (name: string) => {
    const expression = drafts[name];
    if (expression === undefined) {
      return;
    }
    setError(null);
    try {
      await api.updateRule!(name, expression);
      setDrafts((current) => {
        const next = { ...current };
        delete next[name];
        return next;
      });
      reload();
    } catch (cause) {
      // 保存失败时草稿保留，方便用户在原处修改。
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  };

  const execute = async (id: string) => {
    setError(null);
    try {
      const result = await api.executeAction!(id, `ui-${id}-${Date.now()}`);
      setLastResult(`${id}: ${JSON.stringify(result)}`);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
    }
  };

  return (
    <div data-testid="rule-action-panel">
      <Title level={5}>规则</Title>
      {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 8 }} />}
      <List
        size="small"
        dataSource={rules}
        renderItem={(rule) => (
          <List.Item key={rule.name}>
            <Space direction="vertical" style={{ width: '100%' }}>
              <Space wrap>
                <Text code>{rule.name}</Text>
                <Tag>v{rule.version}</Tag>
                <Tag color="gold">{rule.output}</Tag>
              </Space>
              <Space.Compact style={{ width: '100%' }}>
                <Input
                  aria-label={`表达式 ${rule.name}`}
                  value={drafts[rule.name] ?? rule.expression}
                  onChange={(event) =>
                    setDrafts((current) => ({ ...current, [rule.name]: event.target.value }))}
                />
                <Button onClick={() => save(rule.name)} disabled={drafts[rule.name] === undefined}>
                  保存
                </Button>
              </Space.Compact>
            </Space>
          </List.Item>
        )}
      />

      <Title level={5} style={{ marginTop: 16 }}>动作</Title>
      <List
        size="small"
        dataSource={actions}
        renderItem={(action) => (
          <List.Item
            key={action.id}
            actions={[
              <Button key="run" size="small" onClick={() => execute(action.id)}>
                触发
              </Button>,
            ]}
          >
            <Space>
              <Text code>{action.id}</Text>
              <Text>{action.name}</Text>
              <Tag>{action.target}</Tag>
            </Space>
          </List.Item>
        )}
      />
      {lastResult && <Alert style={{ marginTop: 8 }} type="success" message={lastResult} />}
    </div>
  );
}
