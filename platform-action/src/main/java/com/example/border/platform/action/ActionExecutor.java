package com.example.border.platform.action;

import java.util.Map;

/** 实际调用外部系统的执行器。 */
@FunctionalInterface
public interface ActionExecutor {
  /** 执行一次动作。 */
  ActionResult execute(ActionRequest request, Map<String, Object> context);
}
