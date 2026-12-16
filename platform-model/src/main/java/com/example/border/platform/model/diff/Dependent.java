package com.example.border.platform.model.diff;

/**
 * 一个依赖方。
 *
 * @param kind 种类
 * @param name 名称
 */
public record Dependent(DependencyKind kind, String name) {
}
