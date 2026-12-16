package com.example.border.platform.integration.identity;

/**
 * 外部系统中的一个身份标识。
 *
 * @param system 来源系统，如 CRM、ERP
 * @param key    标识字段名，如 customer_id
 * @param value  标识值
 */
public record ExternalIdentity(String system, String key, String value) {

  public ExternalIdentity {
    if (system == null || system.isBlank()) {
      throw new IllegalArgumentException("来源系统不能为空");
    }
    if (key == null || key.isBlank()) {
      throw new IllegalArgumentException("标识字段不能为空");
    }
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("标识值不能为空");
    }
  }

  /** 可读形式，如 {@code CRM.customer_id=C001}。 */
  public String describe() {
    return system + "." + key + "=" + value;
  }
}
