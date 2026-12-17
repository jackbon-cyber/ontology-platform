package com.example.border.platform.model.relationship;

/** 内存实现跑共享契约。 */
class InMemoryRelationshipTypeRepositoryTest extends RelationshipTypeRepositoryContract {

  private final RelationshipTypeStore store = new RelationshipTypeStore();

  @Override
  protected RelationshipTypeRepository repository() {
    return new InMemoryRelationshipTypeRepository(store, "ws-contract");
  }
}
