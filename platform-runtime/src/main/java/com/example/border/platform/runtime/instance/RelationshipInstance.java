package com.example.border.platform.runtime.instance;

/**
 * 一条关系实例。
 *
 * @param id             关系实例 id
 * @param relationshipType 关系类型名
 * @param fromObjectId   起点对象 id
 * @param fromObjectType 起点对象类型
 * @param toObjectId     终点对象 id
 * @param toObjectType   终点对象类型
 */
public record RelationshipInstance(
    String id,
    String relationshipType,
    String fromObjectId,
    String fromObjectType,
    String toObjectId,
    String toObjectType) {

  public RelationshipInstance {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("关系实例 id 不能为空");
    }
    if (relationshipType == null || relationshipType.isBlank()) {
      throw new IllegalArgumentException("关系类型不能为空");
    }
    if (fromObjectId == null || fromObjectId.isBlank() || toObjectId == null || toObjectId.isBlank()) {
      throw new IllegalArgumentException("关系两端对象 id 不能为空");
    }
  }
}
