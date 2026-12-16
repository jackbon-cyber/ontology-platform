package com.example.border.platform.action;

import java.util.ArrayList;
import java.util.List;

/** 内存审计存储：按 Trace ID 还原全过程。 */
public class InMemoryActionAudit {

  private final List<String> stages = new ArrayList<>();
  private String traceId;

  /** 记录阶段。 */
  public void record(String stage, String traceId) {
    this.traceId = traceId;
    stages.add(stage);
  }

  /** 所有阶段。 */
  public List<String> stages() {
    return List.copyOf(stages);
  }

  /** Trace ID。 */
  public String traceId() {
    return traceId;
  }
}
