package com.example.border.platform.model.relationship;

/**
 * 两个对象类型之间的关系类型定义。
 *
 * <p>这是模型层的「边」：它描述 Customer 与 Order 之间可以有什么关系，
 * 而不是某两个具体对象之间已经有了关系（那是 RelationshipInstance）。
 *
 * @param id               稳定标识，如 {@code customer_owns_order}
 * @param sourceObjectType 源对象类型
 * @param targetObjectType 目标对象类型
 * @param cardinality      基数
 * @param reverseName      反向关系名，用于从目标端反查
 */
public record RelationshipType(
    String id,
    String sourceObjectType,
    String targetObjectType,
    Cardinality cardinality,
    String reverseName) {

  public RelationshipType {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("关系类型标识不能为空");
    }
    if (sourceObjectType == null || sourceObjectType.isBlank()) {
      throw new IllegalArgumentException("源对象类型不能为空");
    }
    if (targetObjectType == null || targetObjectType.isBlank()) {
      throw new IllegalArgumentException("目标对象类型不能为空");
    }
    if (cardinality == null) {
      throw new IllegalArgumentException("基数不能为空");
    }
    if (reverseName == null || reverseName.isBlank()) {
      throw new IllegalArgumentException("反向关系名不能为空");
    }
    if (sourceObjectType.equals(targetObjectType) && reverseName.equals(id)) {
      throw new IllegalArgumentException("自反关系的反向名不能与自身相同");
    }
  }
}
