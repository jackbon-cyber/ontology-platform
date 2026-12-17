package com.example.border.platform.model.event;

import java.time.Instant;
import java.util.Map;

/**
 * 一次事件的发布记录。
 *
 * <p>为什么单独记录而不是只存事件定义：定义回答「有哪些事件类型」，
 * 发布记录回答「什么时候真的发生了、载荷是什么」，后者是审计与重放的依据。
 *
 * @param eventId   事件类型标识
 * @param payload   实际载荷
 * @param publishedAt 发布时间
 */
public record EventPublication(String eventId, Map<String, Object> payload, Instant publishedAt) {

  public EventPublication {
    if (eventId == null || eventId.isBlank()) {
      throw new IllegalArgumentException("事件标识不能为空");
    }
    if (publishedAt == null) {
      throw new IllegalArgumentException("发布时间不能为空");
    }
    payload = payload == null ? Map.of() : Map.copyOf(payload);
  }
}
