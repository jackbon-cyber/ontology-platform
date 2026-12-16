package com.example.border.platform.integration.mapping;

/**
 * 一条字段映射错误。
 *
 * @param sourceField 源字段
 * @param targetField 目标字段
 * @param rawValue    原始值
 * @param error       错误说明
 */
public record MappingError(String sourceField, String targetField, Object rawValue, String error) {
}
