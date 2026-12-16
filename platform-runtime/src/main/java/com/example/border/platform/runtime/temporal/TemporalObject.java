package com.example.border.platform.runtime.temporal;

import java.time.Instant;
import java.util.Map;

/**
 * 时态对象版本。
 *
 * @param id 对象 id
 * @param objectType 对象类型
 * @param properties 属性
 * @param validFrom 业务生效时间
 * @param validTo 业务失效时间；当前版本为 null
 * @param recordedAt 记录时间
 */
public record TemporalObject(
    String id,
    String objectType,
    Map<String, Object> properties,
    Instant validFrom,
    Instant validTo,
    Instant recordedAt) {

  public TemporalObject {
    properties = properties == null ? Map.of() : Map.copyOf(properties);
  }
}
