package com.example.border.platform.runtime.graph;

/**
 * 图中的节点。
 *
 * @param id         对象 id
 * @param objectType 对象类型
 * @param depth      距起点的跳数
 */
public record GraphNode(String id, String objectType, int depth) {
}
