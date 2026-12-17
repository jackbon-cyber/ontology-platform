package com.example.border.platform.model.relationship;

import java.util.List;
import java.util.Optional;

/**
 * {@link RelationshipTypeStore} 在单一 Workspace 上的视图。
 *
 * <p>为什么用适配器而不是改写 Store：Store 已按 Workspace 分桶，
 * 其他调用方依赖它的多 Workspace 能力。这里只把「某个 Workspace」这一视角
 * 适配成 {@link RelationshipTypeRepository}，使内存实现与 JDBC 实现共享同一契约。
 */
public class InMemoryRelationshipTypeRepository implements RelationshipTypeRepository {

  private final RelationshipTypeStore store;
  private final String workspace;

  public InMemoryRelationshipTypeRepository(RelationshipTypeStore store, String workspace) {
    this.store = store;
    this.workspace = workspace;
  }

  @Override
  public void save(RelationshipType type) {
    store.save(workspace, type);
  }

  @Override
  public Optional<RelationshipType> find(String id) {
    return store.find(workspace, id);
  }

  @Override
  public List<RelationshipType> all() {
    return store.all(workspace);
  }

  @Override
  public boolean delete(String id) {
    return store.delete(workspace, id);
  }
}
