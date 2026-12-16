package com.example.border.platform.integration.identity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 跨系统同一实体识别（Identity Resolution）。
 *
 * <p>为每个对象分配稳定的平台内部标识，并维护它与各外部系统标识的映射。
 *
 * <p><b>怎么判定「同一实体」</b>：单靠外部标识永远判不了 —— CRM 的
 * {@code customer_id} 与 ERP 的 {@code customer_code} 长得完全不一样。
 * 因此每个对象类型可登记一组「权威匹配字段」（如统一社会信用代码、手机号），
 * 两条记录在这些字段上取值相同即视为同一实体。这比模糊相似度更可控：
 * 权威字段相等是可以写进审计的理由，相似度不行。
 *
 * <p><b>两条安全原则</b>：
 * <ul>
 *   <li>只在权威字段相等时自动合并；
 *   <li>相似但权威字段不同者进人工确认队列，并带上匹配依据与置信度。
 * </ul>
 * 错误地合并两条客户记录比不合并更难收拾：数据会被写到错误的实体上。
 */
public class IdentityResolver {

  /** 对象类型 → (外部标识 → 内部标识)。 */
  private final Map<String, Map<String, String>> internalIdByExternalIdentity =
      new LinkedHashMap<>();

  /** 内部标识 → 已归属的外部标识。 */
  private final Map<String, List<ExternalIdentity>> identitiesByInternalId =
      new LinkedHashMap<>();

  /** 对象类型 → 权威匹配字段。 */
  private final Map<String, List<String>> matchKeysByType = new LinkedHashMap<>();

  /** 对象类型 → (权威字段取值 → 内部标识)，用于快速判定同一实体。 */
  private final Map<String, Map<String, String>> internalIdByMatchValue =
      new LinkedHashMap<>();

  /** 待人工确认的候选。 */
  private final List<MergeCandidate> pendingCandidates = new ArrayList<>();

  /** 合并历史（含拆分）。 */
  private final List<MergeRecord> mergeHistory = new ArrayList<>();

  /** 外部标识的原始归属，拆分时据此归还。 */
  private final Map<String, String> originalOwner = new LinkedHashMap<>();

  /** 手动进入人工队列的相似度门槛。 */
  static final double REVIEW_THRESHOLD = 0.5;

  /**
   * 登记某对象类型的权威匹配字段。
   *
   * @param objectType 对象类型
   * @param matchKeys  字段名，如 {@code taxId}、{@code phone}
   */
  public void registerMatchKeys(String objectType, List<String> matchKeys) {
    matchKeysByType.put(objectType, List.copyOf(matchKeys));
  }

  /**
   * 仅按外部标识解析，返回稳定的内部标识。
   *
   * @param objectType 对象类型
   * @param identity   外部标识
   * @return 内部标识
   */
  public String resolve(String objectType, ExternalIdentity identity) {
    return resolve(objectType, identity, Map.of());
  }

  /**
   * 按外部标识与属性解析，权威字段相同时归入同一实体。
   *
   * @param objectType 对象类型
   * @param identity   外部标识
   * @param attributes 记录属性，用于权威字段比对
   * @return 内部标识
   */
  public String resolve(
      String objectType, ExternalIdentity identity, Map<String, Object> attributes) {
    Map<String, String> index =
        internalIdByExternalIdentity.computeIfAbsent(objectType, key -> new LinkedHashMap<>());
    String identityKey = identityKey(identity);
    String known = index.get(identityKey);
    if (known != null) {
      return known;
    }

    String matched = findByMatchKey(objectType, attributes);
    String internalId = matched != null
        ? matched
        : objectType + "-" + UUID.randomUUID();

    index.put(identityKey, internalId);
    identitiesByInternalId
        .computeIfAbsent(internalId, key -> new ArrayList<>())
        .add(identity);
    originalOwner.putIfAbsent(identityKey, internalId);
    rememberMatchValues(objectType, attributes, internalId);
    return internalId;
  }

  /** 某内部标识下记录的全部外部身份，按登记顺序。 */
  public List<ExternalIdentity> identitiesOf(String internalId) {
    return List.copyOf(identitiesByInternalId.getOrDefault(internalId, List.of()));
  }

  /**
   * 提出一个合并候选。
   *
   * <p>权威字段相等 → 自动合并；否则若证据相似度达到门槛，进人工队列。
   *
   * @param objectType 对象类型
   * @param identity   待判断的外部标识
   * @param attributes 记录属性
   * @param evidence   匹配证据
   * @return 候选
   */
  public MergeCandidate proposeMerge(
      String objectType,
      ExternalIdentity identity,
      Map<String, Object> attributes,
      MatchEvidence evidence) {
    return proposeMerge(objectType, identity, attributes, evidence, null);
  }

  /**
   * 提出合并候选，并可指定建议并入的目标实体。
   *
   * <p>人工审核时总得知道「并入谁」：权威字段无法自动判定时，
   * 由调用方（审核界面）给出建议目标，候选记录里带上它，
   * 确认时即可完成合并。
   *
   * @param objectType 对象类型
   * @param identity   待判断的外部标识
   * @param attributes 记录属性
   * @param evidence   匹配证据
   * @param targetHint 建议并入的内部标识；可为 null
   * @return 候选
   */
  public MergeCandidate proposeMerge(
      String objectType,
      ExternalIdentity identity,
      Map<String, Object> attributes,
      MatchEvidence evidence,
      String targetHint) {
    // 必须先查再登记：resolve 会把本条的权威字段写进索引，
    // 若先 resolve 就会「匹配到自己」，任何记录都会被判为自动合并。
    String targetId = findByMatchKey(objectType, attributes);
    String sourceId = resolve(objectType, identity, attributes);
    boolean sameAuthority = targetId != null && !targetId.equals(sourceId);

    if (sameAuthority) {
      MergeCandidate candidate = new MergeCandidate(
          objectType, targetId, sourceId, identity, evidence, true);
      merge(targetId, sourceId);
      return candidate;
    }
    if (targetId != null && targetId.equals(sourceId)) {
      // 本条就是那个实体本身，无需合并。
      return new MergeCandidate(objectType, targetId, sourceId, identity, evidence, true);
    }

    MergeCandidate candidate = new MergeCandidate(
        objectType,
        targetHint == null ? sourceId : targetHint,
        sourceId, identity, evidence, false);
    if (evidence.confidence() >= REVIEW_THRESHOLD) {
      pendingCandidates.add(candidate);
    }
    return candidate;
  }

  /**
   * 合并两个内部标识。
   *
   * @param targetId 保留的标识
   * @param sourceId 被并入的标识
   */
  public void merge(String targetId, String sourceId) {
    List<ExternalIdentity> moved =
        new ArrayList<>(identitiesByInternalId.getOrDefault(sourceId, List.of()));
    identitiesByInternalId.computeIfAbsent(targetId, key -> new ArrayList<>()).addAll(moved);
    identitiesByInternalId.remove(sourceId);
    for (Map<String, String> index : internalIdByExternalIdentity.values()) {
      index.replaceAll((key, value) -> value.equals(sourceId) ? targetId : value);
    }
    for (Map<String, String> index : internalIdByMatchValue.values()) {
      index.replaceAll((key, value) -> value.equals(sourceId) ? targetId : value);
    }
    mergeHistory.add(new MergeRecord(
        objectTypeOf(targetId), targetId, sourceId, Instant.now(), null));
    pendingCandidates.removeIf(candidate -> candidate.sourceId().equals(sourceId));
  }

  /**
   * 拆分一次误合并。
   *
   * <p>把当初迁来的外部标识还给原标识，并在历史上标记拆分时刻 —— 不删除记录，
   * 否则「曾经合并过」这个事实就丢了。
   *
   * @param targetId 当初保留的标识
   * @param sourceId 当初被并入的标识
   * @throws IllegalArgumentException 找不到未拆分的合并记录
   */
  public void split(String targetId, String sourceId) {
    int index = -1;
    for (int i = 0; i < mergeHistory.size(); i++) {
      MergeRecord record = mergeHistory.get(i);
      if (record.targetId().equals(targetId) && record.sourceId().equals(sourceId)
          && !record.split()) {
        index = i;
        break;
      }
    }
    if (index < 0) {
      throw new IllegalArgumentException("找不到可拆分的合并记录: " + targetId + " ← " + sourceId);
    }
    mergeHistory.set(index, mergeHistory.get(index).splitNow());

    List<ExternalIdentity> targetIdentities =
        identitiesByInternalId.computeIfAbsent(targetId, key -> new ArrayList<>());
    List<ExternalIdentity> toMove = targetIdentities.stream()
        .filter(identity -> sourceId.equals(originalOwner.get(identityKey(identity))))
        .toList();
    targetIdentities.removeAll(toMove);
    identitiesByInternalId.computeIfAbsent(sourceId, key -> new ArrayList<>()).addAll(toMove);
    for (Map<String, String> index2 : internalIdByExternalIdentity.values()) {
      for (ExternalIdentity identity : toMove) {
        index2.put(identityKey(identity), sourceId);
      }
    }
  }

  /** 待人工确认的候选。 */
  public List<MergeCandidate> pendingCandidates() {
    return List.copyOf(pendingCandidates);
  }

  /** 合并历史（含已拆分的记录）。 */
  public List<MergeRecord> mergeHistory() {
    return List.copyOf(mergeHistory);
  }

  /** 人工确认一条候选：合并并移出队列。 */
  public void confirm(MergeCandidate candidate) {
    if (!pendingCandidates.remove(candidate)) {
      throw new IllegalArgumentException("候选不在队列中: " + candidate.describe());
    }
    if (!candidate.targetId().equals(candidate.sourceId())) {
      merge(candidate.targetId(), candidate.sourceId());
    }
  }

  private String findByMatchKey(String objectType, Map<String, Object> attributes) {
    Map<String, String> index = internalIdByMatchValue.getOrDefault(objectType, Map.of());
    for (String key : matchKeysByType.getOrDefault(objectType, List.of())) {
      Object value = attributes.get(key);
      if (value != null) {
        String internalId = index.get(key + "=" + value);
        if (internalId != null) {
          return internalId;
        }
      }
    }
    return null;
  }

  private void rememberMatchValues(
      String objectType, Map<String, Object> attributes, String internalId) {
    Map<String, String> index =
        internalIdByMatchValue.computeIfAbsent(objectType, key -> new LinkedHashMap<>());
    for (String key : matchKeysByType.getOrDefault(objectType, List.of())) {
      Object value = attributes.get(key);
      if (value != null) {
        index.putIfAbsent(key + "=" + value, internalId);
      }
    }
  }

  private static String objectTypeOf(String internalId) {
    int dash = internalId.indexOf('-');
    return dash < 0 ? internalId : internalId.substring(0, dash);
  }

  private static String identityKey(ExternalIdentity identity) {
    return identity.system() + "|" + identity.key() + "|" + identity.value();
  }
}
