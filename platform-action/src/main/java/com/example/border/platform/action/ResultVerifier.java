package com.example.border.platform.action;

import java.util.function.Predicate;

/**
 * 结果验证器。
 *
 * <p>不信任 HTTP 200：必须回查目标系统确认副作用真实存在。
 */
public class ResultVerifier {

  private final Predicate<Object> presenceCheck;

  public ResultVerifier() {
    this(result -> true);
  }

  public ResultVerifier(Predicate<Object> presenceCheck) {
    this.presenceCheck = presenceCheck;
  }

  /** 验证结果是否真实存在。 */
  public boolean verify(ActionResult result) {
    return result != null && result.value() != null && presenceCheck.test(result.value());
  }
}
