package com.example.border.platform.security.audit;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 只追加审计存储。
 *
 * <p>没有 update/delete 实现：任何修改企图都抛异常。
 * 每条记录带前序哈希，链断裂即视为篡改（生产环境应把哈希锚定到外部存储）。
 */
public class AppendOnlyAuditStore {

  private final Map<String, AuditEntry> entries = new LinkedHashMap<>();
  private String lastHash = "";

  /** 追加一条记录。 */
  public String append(String action, String operator) {
    String id = "audit-" + UUID.randomUUID();
    AuditEntry entry = new AuditEntry(
        id, action, operator, Instant.now(), lastHash);
    entries.put(id, entry);
    lastHash = hash(entry);
    return id;
  }

  /** 按 id 查询。 */
  public AuditEntry find(String id) {
    AuditEntry entry = entries.get(id);
    if (entry == null) {
      throw new IllegalArgumentException("审计记录不存在: " + id);
    }
    return entry;
  }

  /** 按追加顺序查询全部。 */
  public List<AuditEntry> all() {
    return List.copyOf(entries.values());
  }

  /** 修改审计记录：永远拒绝（含管理员）。 */
  public void update(String id, String content) {
    throw new AuditTamperException("审计记录不可修改，任何角色均被拒绝");
  }

  /** 删除审计记录：永远拒绝（含管理员）。 */
  public void delete(String id, String operator) {
    throw new AuditTamperException("审计记录不可删除，任何角色均被拒绝");
  }

  /** 校验哈希链。 */
  public boolean verifyChain() {
    String previous = "";
    for (AuditEntry entry : entries.values()) {
      if (!Objects.equals(entry.previousHash(), previous)) {
        return false;
      }
      previous = hash(entry);
    }
    return true;
  }

  private String hash(AuditEntry entry) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      String normalized = entry.id() + "|" + entry.action() + "|" + entry.operator()
          + "|" + entry.timestamp() + "|" + entry.previousHash();
      return HexFormat.of().formatHex(
          digest.digest(normalized.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new AuditTamperException("密码学摘要算法不可用: " + exception.getMessage());
    }
  }
}
