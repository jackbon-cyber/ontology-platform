package com.example.border.platform.app.security;

import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计查询端点。
 *
 * <p>只提供读取：审计存储本身没有 update/delete 实现，任何修改企图都会抛异常，
 * 因此这里也不可能暴露写操作。
 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

  private final AppendOnlyAuditStore auditStore;

  public AuditController(AppendOnlyAuditStore auditStore) {
    this.auditStore = auditStore;
  }

  /**
   * 列出审计记录（按追加顺序）。
   *
   * @return 含哈希链完整性结论的审计摘要
   */
  @GetMapping("/entries")
  public Map<String, Object> entries() {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("chainIntact", auditStore.verifyChain());
    result.put("entries", auditStore.all());
    return result;
  }
}
