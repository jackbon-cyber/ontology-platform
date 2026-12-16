package com.example.border.platform.action;

/** 前置条件检查。 */
@FunctionalInterface
public interface Precondition {
  /** 是否满足。 */
  boolean satisfied();
}
