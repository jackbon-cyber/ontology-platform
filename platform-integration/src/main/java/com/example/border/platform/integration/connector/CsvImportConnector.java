package com.example.border.platform.integration.connector;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CSV / Excel（兼容 CSV 导出）导入连接器。
 *
 * <p>导入型连接器没有「网络意义上的连接」：connect 只是标记可用，
 * 数据文件通过 {@link InputStream} 提供。这样测试用字符串、生产用文件流，
 * 主干逻辑完全一致。
 *
 * <p>值一律按字符串保留，类型转换交给 Data Mapping：
 * 连接器若在这里把 {@code 001} 转成整数，主键前导零就丢了。
 */
public class CsvImportConnector implements OntologyConnector {

  private final String name;
  private final InputStream input;
  private boolean connected;
  private List<String> headers;
  private List<Map<String, Object>> rows;

  public CsvImportConnector(String name, InputStream input) {
    if (name == null || name.isBlank() || input == null) {
      throw new IllegalArgumentException("名称与输入流不能为空");
    }
    this.name = name;
    this.input = input;
  }

  @Override
  public void connect() {
    connected = true;
  }

  @Override
  public void disconnect() {
    connected = false;
  }

  @Override
  public ConnectionTestResult testConnection() {
    try {
      load();
      return ConnectionTestResult.ok(getType(), "csv import stream (" + rows.size() + " rows)");
    } catch (RuntimeException e) {
      return ConnectionTestResult.failure(getType(), e.getMessage());
    }
  }

  @Override
  public List<String> discoverSchemas() {
    return List.of("data");
  }

  @Override
  public SchemaDescriptor getSchema(String schema) {
    load();
    List<ColumnDescriptor> columns = headers.stream()
        .map(header -> new ColumnDescriptor(header, java.sql.Types.VARCHAR, "STRING", true, false))
        .toList();
    return new SchemaDescriptor(schema, List.of(new TableDescriptor("data", columns)));
  }

  @Override
  public List<Map<String, Object>> readData(ReadRequest request) {
    load();
    int start = Math.min(request.offset(), rows.size());
    int end = Math.min(start + Math.max(request.limit(), 0), rows.size());
    List<Map<String, Object>> selected = new ArrayList<>(rows.subList(start, end));
    if (!request.columns().isEmpty()) {
      return selected.stream()
          .map(row -> project(row, request.columns()))
          .toList();
    }
    return selected;
  }

  private Map<String, Object> project(Map<String, Object> row, List<String> columns) {
    Map<String, Object> projected = new LinkedHashMap<>();
    for (String column : columns) {
      projected.put(column, row.get(column));
    }
    return projected;
  }

  @Override
  public QueryResult executeQuery(String query, Map<String, Object> parameters) {
    load();
    return new QueryResult(headers, rows);
  }

  @Override
  public ConnectorCapabilities getCapabilities() {
    return ConnectorCapabilities.readOnly();
  }

  @Override
  public HealthStatus getHealthStatus() {
    // 导入型连接器没有网络连接：流能打开就可用，connect() 只作为显式生命周期提示。
    try {
      load();
      return HealthStatus.healthy();
    } catch (RuntimeException e) {
      return HealthStatus.unavailable(e.getMessage());
    }
  }

  @Override
  public String getType() {
    return "csv";
  }

  /** 首次访问时解析并缓存；重复调用不重复读流。 */
  private void load() {
    if (rows != null) {
      return;
    }
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(input, StandardCharsets.UTF_8))) {
      String headerLine = reader.readLine();
      if (headerLine == null || headerLine.isBlank()) {
        throw new ConnectorException("CSV 缺少表头");
      }
      headers = parseLine(headerLine);
      List<Map<String, Object>> parsed = new ArrayList<>();
      String line;
      while ((line = reader.readLine()) != null) {
        if (line.isBlank()) {
          continue;
        }
        List<String> values = parseLine(line);
        if (values.size() != headers.size()) {
          throw new ConnectorException(
              "CSV 行 " + (parsed.size() + 2) + " 列数不一致：期望 " + headers.size()
                  + "，实际 " + values.size());
        }
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
          row.put(headers.get(i), values.get(i));
        }
        parsed.add(row);
      }
      rows = parsed;
    } catch (IOException e) {
      throw new ConnectorException("读取 CSV 失败: " + e.getMessage(), e);
    }
  }

  /** 解析一行 CSV，支持引号包裹、逗号与转义双引号。 */
  private List<String> parseLine(String line) {
    List<String> values = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean inQuotes = false;
    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      if (c == '"') {
        if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
          current.append('"');
          i++;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (c == ',' && !inQuotes) {
        values.add(current.toString());
        current.setLength(0);
      } else {
        current.append(c);
      }
    }
    values.add(current.toString());
    return values;
  }

}
