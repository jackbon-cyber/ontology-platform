package com.example.border.platform.model.relationship;

import java.util.List;
import java.util.Optional;

/**
 * 关系类型仓储契约。
 *
 * <p>内存实现与 JDBC 实现共用此接口：只有契约一致，
 * 才能用同一套测试验证两种实现的行为相同（5.5 的验收条件）。
 */
public interface RelationshipTypeRepository {

  /**
   * 保存关系类型。
   *
   * @throws IllegalStateException 同源对象上反向名冲突
   */
  void save(RelationshipType type);

  Optional<RelationshipType> find(String id);

  List<RelationshipType> all();

  boolean delete(String id);
}
