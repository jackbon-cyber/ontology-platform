package com.example.border.platform.model.registry;

import com.example.border.platform.model.WorkspaceId;
import java.util.Map;

/**
 * 一个不可变的模型版本快照。
 *
 * <p>为什么是不可变：规格要求「每次发布生成一个不可变的模型版本快照」。
 * 如果运行时能改到快照内容，回滚就失去意义了——旧版本可能已经被就地改坏。
 *
 * @param workspace 所属 Workspace
 * @param version   版本号（Workspace 内唯一）
 * @param content   模型内容（对象类型名 → 定义摘要），不可修改
 */
public record ModelVersion(WorkspaceId workspace, String version, Map<String, String> content) {

  public ModelVersion {
    if (workspace == null) {
      throw new IllegalArgumentException("Workspace 不能为空");
    }
    if (version == null || version.isBlank()) {
      throw new IllegalArgumentException("版本号不能为空");
    }
    // 深拷贝并冻结：调用方持有的原 Map 之后再怎么改都影响不到快照。
    content = content == null ? Map.of() : Map.copyOf(content);
  }
}
