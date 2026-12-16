package com.example.border.platform.integration.connector;

/**
 * 连接器能力声明。
 *
 * <p>调用方据此决定能不能写、能不能开事务，而不是先试一次再失败。
 *
 * @param supportsWrite       是否支持写入
 * @param supportsTransaction 是否支持事务
 * @param supportsPagination  是否支持分页下推
 */
public record ConnectorCapabilities(
    boolean supportsWrite, boolean supportsTransaction, boolean supportsPagination) {

  /** 只读连接器（如 REST 查询、CSV 导入的常见形态）。 */
  public static ConnectorCapabilities readOnly() {
    return new ConnectorCapabilities(false, false, true);
  }

  /** 完整能力的关系型连接器。 */
  public static ConnectorCapabilities full() {
    return new ConnectorCapabilities(true, true, true);
  }
}
