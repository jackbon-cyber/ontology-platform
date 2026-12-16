package com.example.border.platform.integration.connector;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 连接器扩展点的架构守护。
 *
 * <p>规格的验收点是「新增连接器不需修改 ontology-core」。
 * 这条规则把它变成可执行的断言：内核不得反向依赖平台连接器。
 * 一旦有人为了「方便」在内核里 import 了某个连接器，构建立刻红。
 */
class ConnectorExtensionArchitectureTest {

  private static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("com.example.border");
  }

  @Test
  @DisplayName("本体内核不得依赖平台连接器，保证新增数据源不改核心")
  void coreMustNotDependOnConnectors() {
    ArchRule rule = noClasses()
        .that().resideInAPackage("com.example.border.ontology..")
        .should().dependOnClassesThat()
        .resideInAPackage("com.example.border.platform.integration.connector..")
        .because("内核依赖连接器就会让新增数据源变成修改核心代码")
        .allowEmptyShould(true);
    rule.check(classes);
  }

  @Test
  @DisplayName("连接器只依赖 JDK 与平台自有类型，不绑定具体驱动实现")
  void connectorsMustNotDependOnVendorDrivers() {
    ArchRule rule = noClasses()
        .that().resideInAPackage("com.example.border.platform.integration.connector..")
        .should().dependOnClassesThat()
        .resideInAnyPackage("org.postgresql..", "com.mysql..", "com.h2database..")
        .because("驱动应是运行期依赖，编译期绑定厂商 API 会让新增数据源改到已有连接器")
        .allowEmptyShould(true);
    rule.check(classes);
  }
}
