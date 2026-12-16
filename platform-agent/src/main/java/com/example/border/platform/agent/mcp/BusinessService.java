package com.example.border.platform.agent.mcp;

import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.util.Map;

/**
 * 业务服务的单一实现入口。
 *
 * <p>REST Controller、MCP Server、SDK 三条路径都必须调用这个接口，
 * 不允许各自实现一遍业务逻辑。
 */
public interface BusinessService {
  /** 构建上下文。 */
  ContextPackage buildContext(Map<String, Object> arguments);

  /** 执行动作。 */
  ActionOutcome executeAction(Map<String, Object> arguments);
}
