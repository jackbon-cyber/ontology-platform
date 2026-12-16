package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.ontology.model.Ontology;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 0.1 骨架验证：platform-model 能编译、能测试、且确实依赖到 ontology-core。
 *
 * <p>这条测试故意引用 {@link Ontology}，因为若父子 POM 的 relativePath 或坐标配错，
 * 编译期就会失败在这里，而不是等到后面某个业务类才暴露。
 */
class PlatformModelModuleTest {

  @Test
  @DisplayName("平台模块能引用 ontology-core 的元模型类型")
  void canReferenceOntologyCoreMetaModel() {
    assertThat(Ontology.class.getPackageName()).isEqualTo("com.example.border.ontology.model");
  }
}
