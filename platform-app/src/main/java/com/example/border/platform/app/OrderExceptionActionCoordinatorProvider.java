package com.example.border.platform.app;

import com.example.border.platform.app.runtime.OrderExceptionActionCoordinator;

/**
 * 订单异常生产编排器提供者。
 *
 * <p>为什么使用接口而非直接注入具体类：开发模式不创建生产编排器，
 * 通过可选提供者解耦控制器与生产装配，避免循环依赖及空 Bean 注入失败。
 */
public interface OrderExceptionActionCoordinatorProvider {

  /**
   * 获取生产动作编排器。
   *
   * @return 生产编排器；未启用生产路径时返回 null
   */
  OrderExceptionActionCoordinator coordinator();
}
