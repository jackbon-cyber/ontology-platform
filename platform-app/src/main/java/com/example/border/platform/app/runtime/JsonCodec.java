package com.example.border.platform.app.runtime;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 实例属性 JSON 编解码器。
 *
 * <p>只支持本体属性允许的基本标量类型（字符串、数字、布尔），
 * 不引入额外 JSON 依赖，避免与 Spring Boot 的 Jackson 版本产生冲突。
 */
final class JsonCodec {

  private static final String FIELD_SEPARATOR = "\u001F";
  private static final String KEY_VALUE_SEPARATOR = "\u001E";
  private static final String ESCAPE_MARKER = "\u001D";
  private static final String ESCAPED_MARKER = "\u001D\u001C";

  private JsonCodec() {
  }

  /** 将属性 Map 序列化为可持久化文本。 */
  static String write(Map<String, Object> properties) {
    StringBuilder builder = new StringBuilder();
    for (Map.Entry<String, Object> entry : properties.entrySet()) {
      if (entry.getValue() == null) {
        continue;
      }
      if (builder.length() > 0) {
        builder.append(FIELD_SEPARATOR);
      }
      builder.append(escape(entry.getKey()))
          .append(KEY_VALUE_SEPARATOR)
          .append(escape(String.valueOf(entry.getValue())));
    }
    return builder.toString();
  }

  /** 反序列化属性 Map。 */
  static Map<String, Object> read(String serialized) {
    Map<String, Object> properties = new LinkedHashMap<>();
    if (serialized == null || serialized.isEmpty()) {
      return properties;
    }
    for (String field : serialized.split(FIELD_SEPARATOR, -1)) {
      int index = field.indexOf(KEY_VALUE_SEPARATOR);
      if (index < 0) {
        continue;
      }
      properties.put(unescape(field.substring(0, index)), unescape(field.substring(index + 1)));
    }
    return properties;
  }

  private static String escape(String value) {
    return value.replace(ESCAPE_MARKER, ESCAPED_MARKER);
  }

  private static String unescape(String value) {
    return value.replace(ESCAPED_MARKER, ESCAPE_MARKER);
  }
}
