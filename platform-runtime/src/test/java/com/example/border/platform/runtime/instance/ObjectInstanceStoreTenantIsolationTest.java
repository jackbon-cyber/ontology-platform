package com.example.border.platform.runtime.instance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import com.example.border.platform.model.WorkspaceId;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T1/T2/T4：运行时存储按租户隔离，且单租户部署行为不变。 */
class ObjectInstanceStoreTenantIsolationTest {

  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");
  private static final TenantId TENANT_A = TenantId.of("tenant-a");
  private static final TenantId TENANT_B = TenantId.of("tenant-b");

  @Test
  @DisplayName("同一 Workspace 下不同租户的实例互不可见")
  void instancesAreIsolatedByTenant() {
    ObjectInstanceStore store = new ObjectInstanceStore();
    store.save(TENANT_A, WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "A"), 1));
    store.save(TENANT_B, WORKSPACE, new ObjectInstance("c-2", "Customer", Map.of("name", "B"), 1));

    assertThat(store.listByType(TENANT_A, WORKSPACE, "Customer"))
        .extracting(ObjectInstance::id).containsExactly("c-1");
    assertThat(store.listByType(TENANT_B, WORKSPACE, "Customer"))
        .extracting(ObjectInstance::id).containsExactly("c-2");
    assertThat(store.find(TENANT_A, WORKSPACE, "c-2")).isEmpty();
  }

  @Test
  @DisplayName("没有租户上下文时使用默认租户，行为与 V1.0 一致")
  void defaultsToSingleTenantBehaviour() {
    ObjectInstanceStore store = new ObjectInstanceStore();
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "张三"), 1));

    assertThat(store.listByType(WORKSPACE, "Customer")).hasSize(1);
    assertThat(store.find(WORKSPACE, "c-1")).isPresent();
  }

  @Test
  @DisplayName("上下文切换后读取的是对应租户的数据")
  void contextDrivesEffectiveTenant() {
    TenantContext context = new TenantContext();
    ObjectInstanceStore store = new ObjectInstanceStore(context);
    store.save(TENANT_A, WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "A"), 1));
    store.save(TENANT_B, WORKSPACE, new ObjectInstance("c-2", "Customer", Map.of("name", "B"), 1));

    context.runInTenant(TENANT_A, () ->
        assertThat(store.listByType(WORKSPACE, "Customer"))
            .extracting(ObjectInstance::id).containsExactly("c-1"));
    context.runInTenant(TENANT_B, () ->
        assertThat(store.listByType(WORKSPACE, "Customer"))
            .extracting(ObjectInstance::id).containsExactly("c-2"));
  }

  @Test
  @DisplayName("属性声明也按租户隔离")
  void propertyRegistryIsTenantScoped() {
    ObjectInstanceStore store = new ObjectInstanceStore();
    store.registerProperty(TENANT_A, WORKSPACE, "Customer", "creditScore", true);

    assertThat(store.properties(TENANT_A, WORKSPACE, "Customer")).containsExactly("creditScore");
    assertThat(store.properties(TENANT_B, WORKSPACE, "Customer")).isEmpty();
  }
}
