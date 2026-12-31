package com.example.border.platform.app;

import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.InMemoryActionAudit;
import com.example.border.platform.agent.mcp.BusinessService;
import com.example.border.platform.agent.mcp.McpJsonRpcHandler;
import com.example.border.platform.agent.mcp.McpServer;
import com.example.border.platform.agent.registry.AgentRegistry;
import com.example.border.platform.app.runtime.OrderExceptionProductionService;
import com.example.border.platform.app.runtime.ProductionOntologyStore;
import com.example.border.platform.app.security.ProductionAuthorizationInterceptor;
import com.example.border.platform.app.security.ProductionAuthorizationPolicy;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 平台服务入口。
 *
 * <p>REST、MCP 与 SDK 共用同一个 {@link BusinessService} 实现，
 * 避免三套入口各自实现业务语义而逐渐分叉。生产路径通过
 * {@code ontology.production.enabled} 切换到 YAML 权威模型 + JDBC 实例 + 全端点鉴权。
 */
@SpringBootApplication
public class OntologyPlatformApplication implements WebMvcConfigurer {

  /** 服务默认的模型版本；生产由配置覆盖。 */
  public static final String DEFAULT_MODEL_VERSION = "ontology-v3";

  /** Agent 标识。 */
  public static final String AGENT_ID = "agent-platform";

  /** Workspace 标识。 */
  public static final String WORKSPACE_ID = "ws-a";

  /** 生产模式默认租户。 */
  private static final String DEFAULT_TENANT = "default";

  /** 生产路径模型目录（默认保持订单异常域，避免破坏既有测试与生产路径）。 */
  private static final String ONTOLOGY_DIR = "ontology/order-exception";

  /** 客户 VIP 域模型目录。 */
  private static final String CUSTOMER_VIP_ONTOLOGY_DIR = "ontology/customer-vip";

  /** 客户 VIP 域开关值。 */
  private static final String CUSTOMER_VIP_DOMAIN = "customer-vip";

  private final boolean productionEnabled;
  private final String activeDomain;
  private final ProductionAuthorizationPolicy authorizationPolicy;
  private final ProductionOntologyStore productionStore;
  private final AppendOnlyAuditStore auditStore;

  /**
   * 构造并校验生产配置；密钥缺失时 fail-closed。
   *
   * @param productionEnabled 是否启用生产路径
   * @param activeDomain 激活域，默认 order-exception
   * @param signingKey 签名密钥
   * @param jdbcUrl JDBC URL
   * @param jdbcUser 数据库用户
   * @param jdbcPassword 数据库口令
   * @param auditStore 审计存储
   */
  public OntologyPlatformApplication(
      @Value("${ontology.production.enabled:false}") boolean productionEnabled,
      @Value("${ontology.active-domain:order-exception}") String activeDomain,
      @Value("${ontology.security.signing-key:}") String signingKey,
      @Value("${ontology.datasource.url:jdbc:h2:mem:order_exception;DB_CLOSE_DELAY=-1}") String jdbcUrl,
      @Value("${ontology.datasource.user:sa}") String jdbcUser,
      @Value("${ontology.datasource.password:}") String jdbcPassword,
      AppendOnlyAuditStore auditStore) {
    this.productionEnabled = productionEnabled;
    this.activeDomain = activeDomain == null ? "" : activeDomain;
    this.auditStore = auditStore;
    if (!productionEnabled) {
      this.authorizationPolicy = null;
      this.productionStore = null;
      return;
    }
    this.authorizationPolicy = new ProductionAuthorizationPolicy(signingKey);
    this.productionStore = new ProductionOntologyStore(jdbcUrl, jdbcUser, jdbcPassword);
    new com.example.border.ontology.loader.OntologyLoader()
        .load(resolveOntologyDirectory(activeDomain));
  }

  /**
   * 启动服务。
   *
   * @param args 命令行参数
   */
  public static void main(String[] args) {
    SpringApplication.run(OntologyPlatformApplication.class, args);
  }

  /** 上下文流水线。 */
  @Bean
  public ContextPipeline contextPipeline() {
    return new ContextPipeline();
  }

  /** Agent 注册表：默认 Agent 先注册，权限为空（默认拒绝）。 */
  @Bean
  public AgentRegistry agentRegistry() {
    AgentRegistry registry = new AgentRegistry();
    registry.register(AGENT_ID, WORKSPACE_ID);
    return registry;
  }

  /** 审批工作流。 */
  @Bean
  public ApprovalWorkflow approvalWorkflow() {
    return new ApprovalWorkflow();
  }

  /** 动作审计。 */
  @Bean
  public InMemoryActionAudit actionAudit() {
    return new InMemoryActionAudit();
  }

  /** 订单异常生产装配服务（仅生产模式注册）。 */
  @Bean
  @Conditional(value = ProductionEnabledCondition.class)
  public OrderExceptionProductionService orderExceptionProductionService(
      ApprovalWorkflow approvals, InMemoryActionAudit actionAudit) {
    return new OrderExceptionProductionService(
        productionStore, DEFAULT_TENANT, WORKSPACE_ID, approvals, actionAudit);
  }

  /** 提供生产编排器的独立组件，避免控制器直接依赖应用类造成循环构造。 */
  @Bean
  @Conditional(value = ProductionEnabledCondition.class)
  public OrderExceptionActionCoordinatorProvider orderExceptionActionCoordinatorProvider(
      OrderExceptionProductionService service) {
    return () -> service.actionCoordinator();
  }

  /** 客户 VIP 域生产装配服务（仅生产模式且激活 customer-vip 域时注册）。 */
  @Bean
  @Conditional(value = ProductionEnabledCondition.class)
  public com.example.border.platform.app.runtime.CustomerVipProductionService customerVipProductionService(
      ApprovalWorkflow approvals, InMemoryActionAudit actionAudit) {
    return new com.example.border.platform.app.runtime.CustomerVipProductionService(
        productionStore, DEFAULT_TENANT, approvals, actionAudit,
        new com.example.border.platform.app.runtime.CrmSyncStub());
  }

  /** 客户 VIP 域控制器（仅生产模式且激活 customer-vip 域时注册）。 */
  @Bean
  @Conditional(value = CustomerVipEnabledCondition.class)
  public com.example.border.platform.app.web.CustomerVipController customerVipController(
      com.example.border.platform.app.runtime.CustomerVipProductionService service) {
    return new com.example.border.platform.app.web.CustomerVipController(service);
  }

  /** 生产签名令牌策略（仅生产模式注册）。 */
  @Bean
  @Conditional(value = ProductionEnabledCondition.class)
  public ProductionAuthorizationPolicy productionAuthorizationPolicy() {
    return authorizationPolicy;
  }

  /** 生产实例仓储（仅生产模式注册，供语义控制器与图服务复用）。 */
  @Bean
  @Conditional(value = ProductionEnabledCondition.class)
  public ProductionOntologyStore productionOntologyStore() {
    return productionStore;
  }

  /** 生产语义端点装配条件。 */
  public static final class ProductionEnabledCondition
      implements org.springframework.context.annotation.Condition {
    private ProductionEnabledCondition() {}

    @Override
    public boolean matches(
        org.springframework.context.annotation.ConditionContext context,
        org.springframework.core.type.AnnotatedTypeMetadata metadata) {
      return Boolean.parseBoolean(
          context.getEnvironment().getProperty("ontology.production.enabled", "false"));
    }
  }

  /** 客户 VIP 域端点装配条件：生产模式且显式激活 customer-vip。 */
  public static final class CustomerVipEnabledCondition
      implements org.springframework.context.annotation.Condition {
    private CustomerVipEnabledCondition() {}

    @Override
    public boolean matches(
        org.springframework.context.annotation.ConditionContext context,
        org.springframework.core.type.AnnotatedTypeMetadata metadata) {
      return Boolean.parseBoolean(
          context.getEnvironment().getProperty("ontology.production.enabled", "false"))
          && CUSTOMER_VIP_DOMAIN.equals(
              context.getEnvironment().getProperty("ontology.active-domain", "order-exception"));
    }
  }

  /** 动作引擎；生产路径由订单异常编排器接管，记录型实现仅用于旧开发模式。 */
  @Bean
  public com.example.border.platform.action.ActionEngine actionEngine(
      InMemoryActionAudit audit, ApprovalWorkflow approvals) {
    com.example.border.platform.action.ActionExecutor executor = (request, context) ->
        new com.example.border.platform.action.ActionResult(
            Map.of("action_id", request.actionId(), "executed", true));
    return new com.example.border.platform.action.ActionEngine(
        executor, new com.example.border.platform.action.RiskAssessor(),
        approvals, new com.example.border.platform.action.ResultVerifier(), audit);
  }

  /** 业务服务唯一实现。 */
  @Bean
  public BusinessService businessService(
      ContextPipeline pipeline, com.example.border.platform.action.ActionEngine engine) {
    return new BusinessService() {
      @Override
      public ContextPackage buildContext(Map<String, Object> arguments) {
        ContextRequest request = new ContextRequest(
            String.valueOf(arguments.getOrDefault("workspace_id", WORKSPACE_ID)),
            String.valueOf(arguments.getOrDefault("task", "")),
            String.valueOf(arguments.getOrDefault("model_version", DEFAULT_MODEL_VERSION)),
            arguments);
        return pipeline.build(request);
      }

      @Override
      public com.example.border.platform.action.ActionOutcome executeAction(
          Map<String, Object> arguments) {
        com.example.border.platform.action.ActionRequest request =
            new com.example.border.platform.action.ActionRequest(
                String.valueOf(arguments.get("action_id")),
                String.valueOf(arguments.getOrDefault("idempotency_key", "")),
                arguments);
        com.example.border.platform.action.Precondition precondition = () -> true;
        return engine.execute(
            request, Map.of("trace_id", String.valueOf(arguments.getOrDefault("trace_id", ""))),
            precondition);
      }
    };
  }

  /** MCP Server：只做协议适配，业务全部委托 BusinessService。 */
  @Bean
  public McpServer mcpServer(BusinessService service) {
    return new McpServer(service);
  }

  /**
   * 标准 MCP JSON-RPC 处理器。
   *
   * <p>生产模式下 {@code execute_action} 的订单异常动作路由到幂等+回读编排器；
   * 编排器不存在（开发模式）或动作不匹配时返回 {@code null} 回落业务服务链路，
   * 避免把未知动作误报为已执行。用 {@link org.springframework.beans.factory.ObjectProvider}
   * 可选注入，避免开发模式因缺少生产 Bean 而启动失败。
   */
  @Bean
  public McpJsonRpcHandler mcpJsonRpcHandler(McpServer mcpServer,
      org.springframework.beans.factory.ObjectProvider<OrderExceptionActionCoordinatorProvider>
          actionProvider) {
    final OrderExceptionActionCoordinatorProvider provider = actionProvider.getIfAvailable();
    return new McpJsonRpcHandler(mcpServer, arguments -> {
      if (!"resolveOrderException".equals(String.valueOf(arguments.get("action_id")))
          || provider == null || provider.coordinator() == null) {
        return null;
      }
      return provider.coordinator().execute(
          new com.example.border.platform.action.ActionRequest(
              "resolveOrderException",
              String.valueOf(arguments.getOrDefault("idempotency_key", "")),
              arguments));
    });
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/api/**")
        .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
        .allowedHeaders("*");
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    if (productionEnabled) {
      registry.addInterceptor(
              new ProductionAuthorizationInterceptor(authorizationPolicy, auditStore))
          .addPathPatterns("/api/**");
      return;
    }
    registry.addInterceptor(new com.example.border.platform.app.security.WriteAuthorizationInterceptor(
            new com.example.border.platform.app.security.WriteAuthorizer(), auditStore))
        .addPathPatterns("/api/model/**");
  }

  /** 解析权威模型目录，classpath jar 场景退化为工作目录资源路径。 */
  private static Path resolveOntologyDirectory(String domain) {
    String directory = CUSTOMER_VIP_DOMAIN.equals(domain)
        ? CUSTOMER_VIP_ONTOLOGY_DIR : ONTOLOGY_DIR;
    try {
      return Path.of(new ClassPathResource(directory + "/ontology.yaml")
          .getFile().getAbsolutePath()).getParent();
    } catch (java.io.IOException exception) {
      return Path.of("src/main/resources", directory);
    }
  }
}
