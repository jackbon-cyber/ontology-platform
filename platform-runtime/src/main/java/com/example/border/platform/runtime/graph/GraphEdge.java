package com.example.border.platform.runtime.graph;

/**
 * 图中的边。
 *
 * @param id              关系实例 id
 * @param relationshipType 关系类型
 * @param fromId          起点
 * @param toId            终点
 * @param depth           该边所在的跳数层级
 */
public record GraphEdge(
    String id, String relationshipType, String fromId, String toId, int depth) {
}
