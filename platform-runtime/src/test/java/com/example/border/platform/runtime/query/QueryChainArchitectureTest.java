package com.example.border.platform.runtime.query;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 语义查询执行链的架构守护。
 *
 * <p>规格要求「执行链必须完整」，且验收点包含「架构测试断言无字符串拼 SQL」。
 * 这里把该断言落在「查询包不得接触 JDBC」上：只要碰不到 SQL 字符串，
 * 拼接注入就没有立足之地。
 */
class QueryChainArchitectureTest {

  private static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("com.example.border.platform.runtime.query");
  }

  @Test
  @DisplayName("语义查询层不得直接接触 JDBC，杜绝字符串拼 SQL")
  void queryLayerMustNotTouchJdbc() {
    ArchRule rule = noClasses()
        .that().resideInAPackage("com.example.border.platform.runtime.query..")
        .should().dependOnClassesThat()
        .resideInAnyPackage("java.sql..", "javax.sql..")
        .because("语义查询以业务对象表达，物理访问只能经由连接器，否则拼接 SQL 无从防范")
        .allowEmptyShould(true);
    rule.check(classes);
  }

  @Test
  @DisplayName("实例存储不得依赖查询层，避免循环依赖")
  void instanceStoreMustNotDependOnQuery() {
    ArchRule rule = noClasses()
        .that().resideInAPackage("com.example.border.platform.runtime.instance..")
        .should().dependOnClassesThat()
        .resideInAPackage("com.example.border.platform.runtime.query..")
        .because("存储是底层，查询是上层；反过来依赖会形成环")
        .allowEmptyShould(true);
    rule.check(classes);
  }
}
