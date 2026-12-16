package com.example.border.platform.logic.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * State Machine Engine。
 *
 * <p>验收点：CREATED → SHIPPED 被拒绝并列出合法目标；
 * PENDING_PAYMENT → PAID 在无支付记录时被拒绝。
 */
class StateMachineEngineTest {

  private StateMachineDefinition orderMachine() {
    return new StateMachineDefinition(
        "Order", "CREATED",
        List.of(
            new TransitionDefinition("pay", "CREATED", "PENDING_PAYMENT", Set.of()),
            new TransitionDefinition("confirm_payment", "PENDING_PAYMENT", "PAID",
                Set.of("payment_recorded")),
            new TransitionDefinition("ship", "PAID", "SHIPPED", Set.of())));
  }

  @Test
  @DisplayName("非法跳转被拒绝并列出合法目标")
  void illegalTransitionListsAllowedTargets() {
    StateMachineEngine engine = new StateMachineEngine(List.of(orderMachine()));

    assertThatThrownBy(() -> engine.transition(
        "Order", "CREATED", "SHIPPED", "pay", Map.of()))
        .isInstanceOf(StateMachineException.class)
        .hasMessageContaining("SHIPPED")
        .hasMessageContaining("PENDING_PAYMENT");
  }

  @Test
  @DisplayName("业务条件不满足时拒绝")
  void businessConditionRejected() {
    StateMachineEngine engine = new StateMachineEngine(List.of(orderMachine()));

    assertThatThrownBy(() -> engine.transition(
        "Order", "PENDING_PAYMENT", "PAID", "confirm_payment", Map.of("payment_recorded", false)))
        .isInstanceOf(StateMachineException.class)
        .hasMessageContaining("payment_recorded");
  }

  @Test
  @DisplayName("条件满足后合法跳转")
  void legalTransition() {
    StateMachineEngine engine = new StateMachineEngine(List.of(orderMachine()));

    StateTransition result = engine.transition(
        "Order", "PENDING_PAYMENT", "PAID", "confirm_payment",
        Map.of("payment_recorded", true));

    assertThat(result.from()).isEqualTo("PENDING_PAYMENT");
    assertThat(result.to()).isEqualTo("PAID");
    assertThat(result.action()).isEqualTo("confirm_payment");
    assertThat(result.timestamp()).isNotNull();
  }

  @Test
  @DisplayName("未知动作被拒绝")
  void unknownActionRejected() {
    StateMachineEngine engine = new StateMachineEngine(List.of(orderMachine()));

    assertThatThrownBy(() -> engine.transition(
        "Order", "CREATED", "PENDING_PAYMENT", "unknown", Map.of()))
        .isInstanceOf(StateMachineException.class)
        .hasMessageContaining("unknown");
  }

  @Test
  @DisplayName("列出当前状态的合法目标")
  void legalTargets() {
    StateMachineEngine engine = new StateMachineEngine(List.of(orderMachine()));

    assertThat(engine.legalTargets("Order", "PAID")).containsExactly("SHIPPED");
    assertThat(engine.legalTargets("Order", "SHIPPED")).isEmpty();
  }

  @Test
  @DisplayName("未定义对象类型报错")
  void unknownObjectTypeRejected() {
    StateMachineEngine engine = new StateMachineEngine(List.of());

    assertThatThrownBy(() -> engine.legalTargets("Missing", "CREATED"))
        .isInstanceOf(StateMachineException.class)
        .hasMessageContaining("Missing");
  }

  @Test
  @DisplayName("动作必须匹配起点与终点状态")
  void actionMustMatchEndpoints() {
    StateMachineEngine engine = new StateMachineEngine(List.of(orderMachine()));

    assertThatThrownBy(() -> engine.transition(
        "Order", "CREATED", "PAID", "pay", Map.of()))
        .isInstanceOf(StateMachineException.class)
        .hasMessageContaining("PAID");
  }
}
