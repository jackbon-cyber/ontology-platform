package com.example.border.platform.context.pipeline;

import java.util.Map;

/** 上下文对象。 */
public record ContextObject(String id, String objectType, Map<String, Object> properties) {
}
