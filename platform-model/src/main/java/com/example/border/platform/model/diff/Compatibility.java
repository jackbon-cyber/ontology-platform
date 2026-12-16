package com.example.border.platform.model.diff;

/**
 * 兼容性判定。
 *
 * <p>只分两档而不是三档：规格要求「自动兼容」与「需要人工调整」，
 * 中间档位在没有真实迁移工具前只是好看，反而让放行标准变模糊。
 */
public enum Compatibility {
  /** 自动兼容：旧数据与旧调用方无需改动。 */
  COMPATIBLE,
  /** 需要人工调整：数据或调用方必须迁移。 */
  NEEDS_MANUAL_FIX
}
