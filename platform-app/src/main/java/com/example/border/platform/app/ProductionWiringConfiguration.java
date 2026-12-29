package com.example.border.platform.app;

import com.example.border.platform.app.runtime.OrderExceptionGraphQueryService;
import com.example.border.platform.app.runtime.OrderExceptionProductionService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 生产路径 Bean 装配：生产语义控制器由自身条件注解按模式扫描注册，
 * 此处仅负责有界图遍历服务。
 */
@Configuration
public class ProductionWiringConfiguration {

  /**
   * 仅生产模式注册有界图遍历服务。
   *
   * @param service 订单异常生产装配服务
   * @return 图遍历服务
   */
  @Bean
  @ConditionalOnProperty(name = "ontology.production.enabled", havingValue = "true")
  public OrderExceptionGraphQueryService orderExceptionGraphQueryService(
      OrderExceptionProductionService service) {
    return new OrderExceptionGraphQueryService(service.store());
  }
}
