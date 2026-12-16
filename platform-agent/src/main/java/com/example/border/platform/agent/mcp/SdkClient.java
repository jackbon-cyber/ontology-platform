package com.example.border.platform.agent.mcp;

import com.example.border.platform.context.pipeline.ContextPackage;
import java.util.Map;

/**
 * SDK 客户端：与 MCP / REST 共用同一个 {@link BusinessService}。
 *
 * <p>SDK 里不写任何业务规则，只是把方法名映射到服务调用。
 */
public class SdkClient {

  private final BusinessService service;

  public SdkClient(BusinessService service) {
    this.service = service;
  }

  /** 构建上下文。 */
  public ContextPackage buildContext(Map<String, Object> arguments) {
    return service.buildContext(arguments);
  }
}
