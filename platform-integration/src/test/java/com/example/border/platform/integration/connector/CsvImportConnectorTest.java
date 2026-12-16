package com.example.border.platform.integration.connector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CSV / Excel 导入连接器。
 *
 * <p>Excel 部分按 CSV 兼容路径处理：V1.0 验收重点是「四类连接器均可连通测试」
 * 与「导入后字段映射可继续工作」，真正的二进制 Excel 解析可在接入层扩展。
 * 这里先把导入语义与错误处理钉住。
 */
class CsvImportConnectorTest {

  @Test
  @DisplayName("CSV 按表头解析为行，保留列顺序")
  void parsesCsvWithHeader() {
    String csv = "customer_id,name,amount\nC001,张三,100.50\nC002,李四,200";
    CsvImportConnector connector = new CsvImportConnector("csv-1", stream(csv));

    QueryResult result = connector.executeQuery("SELECT * FROM data", Map.of());

    assertThat(result.columns()).containsExactly("customer_id", "name", "amount");
    assertThat(result.rows()).hasSize(2);
    assertThat(result.rows().get(0)).containsEntry("name", "张三");
  }

  @Test
  @DisplayName("带引号的字段支持逗号与转义双引号")
  void handlesQuotedFields() {
    String csv = "id,note\n1,\"a,b\"\n2,\"他说\"\"你好\"\"\"";
    CsvImportConnector connector = new CsvImportConnector("csv-2", stream(csv));

    QueryResult result = connector.executeQuery("SELECT * FROM data", Map.of());

    assertThat(result.rows().get(0).get("note")).isEqualTo("a,b");
    assertThat(result.rows().get(1).get("note")).isEqualTo("他说\"你好\"");
  }

  @Test
  @DisplayName("表头缺失时给出明确错误")
  void missingHeaderIsReported() {
    CsvImportConnector connector = new CsvImportConnector("csv-3", stream(""));

    assertThatThrownBy(() -> connector.executeQuery("SELECT * FROM data", Map.of()))
        .isInstanceOf(ConnectorException.class)
        .hasMessageContaining("表头");
  }

  @Test
  @DisplayName("列数不一致的行被记为错误，不静默丢字段")
  void inconsistentRowIsReported() {
    String csv = "id,name\n1,张三\n2";
    CsvImportConnector connector = new CsvImportConnector("csv-4", stream(csv));

    assertThatThrownBy(() -> connector.executeQuery("SELECT * FROM data", Map.of()))
        .isInstanceOf(ConnectorException.class)
        .hasMessageContaining("列数");
  }

  @Test
  @DisplayName("导入连接器是只读、无事务能力")
  void capabilities() {
    CsvImportConnector connector = new CsvImportConnector("csv-5", stream("id\n1"));

    assertThat(connector.getType()).isEqualTo("csv");
    assertThat(connector.getCapabilities().supportsWrite()).isFalse();
    assertThat(connector.getCapabilities().supportsTransaction()).isFalse();
  }

  @Test
  @DisplayName("testConnection 对可解析内容返回成功")
  void testConnectionSucceedsForReadableInput() {
    CsvImportConnector connector = new CsvImportConnector("csv-6", stream("id\n1"));

    ConnectionTestResult result = connector.testConnection();

    assertThat(result.success()).isTrue();
    assertThat(result.databaseVersion()).contains("csv");
  }

  @Test
  @DisplayName("testConnection 对不可解析内容返回失败原因")
  void testConnectionFailsForBrokenInput() {
    CsvImportConnector connector = new CsvImportConnector("csv-7", stream(""));

    ConnectionTestResult result = connector.testConnection();

    assertThat(result.success()).isFalse();
    assertThat(result.reason()).isNotBlank();
  }

  @Test
  @DisplayName("readData 支持分页裁剪")
  void readDataPaginates() {
    String csv = "id\n1\n2\n3";
    CsvImportConnector connector = new CsvImportConnector("csv-8", stream(csv));
    connector.connect();

    assertThat(connector.readData(new ReadRequest("data", java.util.List.of(), 2, 1)))
        .extracting(row -> row.get("id"))
        .containsExactly("2", "3");
  }

  private static InputStream stream(String text) {
    return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
  }
}
