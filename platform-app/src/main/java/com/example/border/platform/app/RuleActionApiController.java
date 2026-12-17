package com.example.border.platform.app;

import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.logic.rule.ExpressionParser;
import com.example.border.platform.logic.rule.RuleDefinition;
import com.example.border.platform.logic.rule.RuleEngine;
import com.example.border.platform.logic.rule.RuleEvaluation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 规则与动作的 REST 端点。
 *
 * <p>规则表达式用 {@link ExpressionParser} 校验（与运行时同一套解析器，
 * 避免界面能存下运行时读不懂的表达式）；动作执行交给已有的 {@link ActionEngine}。
 *
 * <p>规则以「可变表 + 不可变快照」的方式保存：编辑时先校验再替换，
 * 校验失败时表格不动，保证「非法表达式不会污染已生效的规则」。
 */
@RestController
@RequestMapping("/api/model")
public class RuleActionApiController {

  /** 默认 Workspace。 */
  static final String DEFAULT_WORKSPACE = ModelApiController.DEFAULT_WORKSPACE;

  /** 预置规则名。 */
  static final String CREDIT_RISK_RULE = "credit-risk-rule";

  /** 预置动作标识。 */
  static final String CREATE_FOLLOW_UP = "CreateFollowUp";

  /** Workspace → (规则名 → 可变定义)。 */
  private final Map<String, Map<String, MutableRule>> rules = new LinkedHashMap<>();

  /** 可执行动作清单，供界面展示。 */
  private static final List<Map<String, String>> ACTIONS = List.of(
      Map.of("id", CREATE_FOLLOW_UP, "name", "创建跟进任务", "target", "Customer"),
      Map.of("id", "RestrictCredit", "name", "限制授信", "target", "Customer"));

  private final ActionEngine actionEngine;

  public RuleActionApiController(ActionEngine actionEngine) {
    this.actionEngine = actionEngine;
  }

  /**
   * 列出规则。
   *
   * @param workspace Workspace 标识
   * @return 规则摘要
   */
  @GetMapping("/rules")
  public List<Map<String, String>> listRules(
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return new ArrayList<>(table(workspace).values()).stream()
        .map(rule -> {
          Map<String, String> summary = new LinkedHashMap<>();
          summary.put("name", rule.name);
          summary.put("version", rule.version);
          summary.put("expression", rule.expression);
          summary.put("output", rule.output);
          return summary;
        })
        .toList();
  }

  /**
   * 修改规则表达式。
   *
   * <p>先用解析器校验，再替换；校验失败时抛出 400，旧值保持不变。
   *
   * @param name      规则名
   * @param body      {@code {"expression": "overdueDays > 60"}}
   * @param workspace Workspace 标识
   * @return 更新后的规则
   */
  @PutMapping("/rules/{name}")
  public Map<String, String> updateRule(
      @PathVariable("name") String name,
      @RequestBody final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    Map<String, MutableRule> table = table(workspace);
    MutableRule existing = table.get(name);
    if (existing == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "规则不存在: " + name);
    }
    String expression = body.get("expression") == null
        ? null : String.valueOf(body.get("expression"));
    if (expression == null || expression.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "表达式不能为空");
    }
    try {
      // 用与运行时相同的解析器校验，非法表达式在这里就失败。
      ExpressionParser.parse(expression);
    } catch (RuntimeException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "表达式非法: " + exception.getMessage());
    }
    MutableRule updated = new MutableRule(name, existing.version, expression, existing.output);
    table.put(name, updated);
    return Map.of("name", updated.name, "expression", updated.expression,
        "version", updated.version);
  }

  /**
   * 评估某条规则。
   *
   * @param name      规则名
   * @param facts     事实数据
   * @param workspace Workspace 标识
   * @return 评估结果
   */
  @PostMapping("/rules/{name}/evaluate")
  public Map<String, Object> evaluateRule(
      @PathVariable("name") String name,
      @RequestBody final Map<String, Object> facts,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    MutableRule rule = table(workspace).get(name);
    if (rule == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "规则不存在: " + name);
    }
    RuleDefinition definition = new RuleDefinition(
        rule.name, rule.version, rule.expression, rule.output, Set.of());
    RuleEngine engine = new RuleEngine(List.of(definition));
    RuleEvaluation evaluation;
    try {
      evaluation = engine.evaluate(name, facts);
    } catch (RuntimeException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("rule", name);
    result.put("matched", evaluation.matched());
    result.put("output", evaluation.output());
    return result;
  }

  /**
   * 列出可执行动作。
   *
   * @return 动作清单
   */
  @GetMapping("/actions")
  public List<Map<String, String>> listActions() {
    return ACTIONS;
  }

  /**
   * 触发动作。
   *
   * @param id        动作标识
   * @param body      含 {@code idempotency_key} 与可选上下文
   * @param workspace Workspace 标识
   * @return 执行结果
   */
  @PostMapping("/actions/{id}/execute")
  public ActionOutcome executeAction(
      @PathVariable("id") String id,
      @RequestBody(required = false) final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    boolean known = ACTIONS.stream().anyMatch(action -> id.equals(action.get("id")));
    if (!known) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "动作不存在: " + id);
    }
    Map<String, Object> arguments = body == null ? Map.of() : body;
    ActionRequest request = new ActionRequest(
        id,
        String.valueOf(arguments.getOrDefault("idempotency_key", "")),
        arguments);
    return actionEngine.execute(request,
        Map.of("trace_id", String.valueOf(arguments.getOrDefault("trace_id", "")),
            "workspace_id", workspace),
        () -> true);
  }

  /** 取或初始化某 Workspace 的规则表，首访时装入预置规则。 */
  private Map<String, MutableRule> table(String workspace) {
    return rules.computeIfAbsent(workspace, key -> {
      Map<String, MutableRule> seeded = new LinkedHashMap<>();
      seeded.put(CREDIT_RISK_RULE,
          new MutableRule(CREDIT_RISK_RULE, "1", "overdueDays > 30", "HIGH_RISK"));
      return seeded;
    });
  }

  /** 可修改的规则定义；{@link RuleDefinition} 本身不可变，编辑需要替换整个对象。 */
  private static final class MutableRule {
    private final String name;
    private final String version;
    private final String expression;
    private final String output;

    private MutableRule(String name, String version, String expression, String output) {
      this.name = name;
      this.version = version;
      this.expression = expression;
      this.output = output;
    }
  }
}
