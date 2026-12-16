package com.example.border.platform.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 幂等、重试与结果验证。
 *
 * <p>验收点：同键重复提交只建一个任务；接口 200 但回查不存在时判失败；
 * 超时重试后超过次数告警。
 */
class IdempotencyAndRetryTest {

  @Test
  @DisplayName("同键重复提交只建一个任务")
  void sameKeyCreatesOnlyOneTask() {
    IdempotencyGate gate = new IdempotencyGate();
    AtomicInteger tasks = new AtomicInteger();

    for (int i = 0; i < 3; i++) {
      ActionRequest request = new ActionRequest("create", "key-1", Map.of("name", "A"));
      if (gate.claim(request)) {
        tasks.incrementAndGet();
      }
    }

    assertThat(tasks.get()).isEqualTo(1);
  }

  @Test
  @DisplayName("同键不同请求体被拒绝")
  void sameKeyDifferentBodyRejected() {
    IdempotencyGate gate = new IdempotencyGate();
    gate.claim(new ActionRequest("create", "key-1", Map.of("name", "A")));

    assertThatThrownBy(() -> gate.claim(
        new ActionRequest("create", "key-1", Map.of("name", "B"))))
        .isInstanceOf(ActionException.class)
        .hasMessageContaining("幂等");
  }

  @Test
  @DisplayName("超时重试超过次数后告警")
  void retryExhaustionAlerts() {
    RetryPolicy policy = new RetryPolicy(3);
    AtomicInteger attempts = new AtomicInteger();

    assertThatThrownBy(() -> policy.execute(() -> {
      attempts.incrementAndGet();
      throw new ActionException("timeout");
    }))
        .isInstanceOf(ActionException.class)
        .hasMessageContaining("重试");
    assertThat(attempts.get()).isEqualTo(3);
  }

  @Test
  @DisplayName("重试成功后返回结果")
  void retrySucceeds() {
    RetryPolicy policy = new RetryPolicy(3);
    AtomicInteger attempts = new AtomicInteger();

    String result = policy.execute(() -> {
      if (attempts.incrementAndGet() < 2) {
        throw new ActionException("transient");
      }
      return "ok";
    });

    assertThat(result).isEqualTo("ok");
    assertThat(attempts.get()).isEqualTo(2);
  }

  @Test
  @DisplayName("接口 200 但回查不存在判失败")
  void successStatusDoesNotImplySuccess() {
    ResultVerifier verifier = new ResultVerifier(value -> false);

    assertThat(verifier.verify(new ActionResult("200 OK"))).isFalse();
  }
}
