package com.example.border.platform.model;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 0.2 架构守护：隔离不能靠自觉。
 *
 * <p>每条规则都对应一个具体的失败场景，而不只是抽象的整洁要求 ——
 * 它的价值在于「将来有人写错时构建会失败」。
 */
class WorkspaceIsolationArchitectureTest {

  private static JavaClasses platformClasses;

  @BeforeAll
  static void importClasses() {
    platformClasses = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("com.example.border.platform");
  }

  @Test
  @DisplayName("仓储类不得直接拿 JDBC 连接，否则绕过统一过滤")
  void repositoriesMustNotTakeRawConnections() {
    ArchRule rule = noClasses()
        .that().haveSimpleNameEndingWith("Repository")
        .should().dependOnClassesThat().haveFullyQualifiedName("java.sql.Connection")
        .because("直接持有 Connection 就绕过了 BaseRepository 强制的 workspace_id 过滤")
        .allowEmptyShould(true);

    rule.check(platformClasses);
  }

  @Test
  @DisplayName("主代码不得依赖测试类")
  void mainClassesMustNotDependOnTestClasses() {
    ArchRule rule = noClasses()
        .that().resideInAPackage("com.example.border.platform..")
        .should().dependOnClassesThat().haveSimpleNameEndingWith("Test")
        .because("主代码依赖测试类说明职责放错了位置")
        .allowEmptyShould(true);

    rule.check(platformClasses);
  }

  @Test
  @DisplayName("上下文类不得被业务类直接 new 出来，必须由容器注入")
  void workspaceContextMustNotBeInstantiatedDirectly() {
    // 若每个业务类各自 new 一个 WorkspaceContext，ThreadLocal 就成了多个独立副本，
    // 隔离条件会在某条链路上丢失。它必须是单例注入。
    ArchRule rule = noClasses()
        .that().resideOutsideOfPackage("com.example.border.platform.model")
        .should().dependOnClassesThat().haveFullyQualifiedName(WorkspaceContext.class.getName())
        .because("WorkspaceContext 必须作为单例注入，不能每次 new 出一个新副本")
        .allowEmptyShould(true);

    rule.check(platformClasses);
  }
}
