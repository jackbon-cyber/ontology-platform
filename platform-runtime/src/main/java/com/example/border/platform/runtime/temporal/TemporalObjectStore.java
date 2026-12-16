package com.example.border.platform.runtime.temporal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 时态对象存储：业务时间（valid_from/valid_to）与记录时间（recorded_at）双轴。
 *
 * <p>新版本写入时把上一个版本的 valid_to 设为新版本的 valid_from，
 * 形成连续时间轴；历史版本只追加不覆盖。
 */
public class TemporalObjectStore {

  private final Map<String, List<TemporalObject>> versions = new LinkedHashMap<>();

  /**
   * 写入一个新版本。
   *
   * @param id 对象 id
   * @param objectType 对象类型
   * @param properties 属性
   * @param validFrom 业务生效时间
   * @param recordedAt 记录时间
   * @throws TemporalConflictException 覆盖历史或时间倒置
   */
  public void put(
      String id, String objectType, Map<String, Object> properties,
      Instant validFrom, Instant recordedAt) {
    if (recordedAt.isBefore(validFrom)) {
      throw new TemporalConflictException("记录时间不能早于业务生效时间");
    }
    List<TemporalObject> history = versions.computeIfAbsent(id, ignored -> new ArrayList<>());
    if (history.stream().anyMatch(version -> !version.validFrom().isBefore(validFrom))) {
      throw new TemporalConflictException("历史版本不可被覆盖");
    }
    for (int i = 0; i < history.size(); i++) {
      TemporalObject previous = history.get(i);
      if (previous.validTo() == null) {
        history.set(i, new TemporalObject(
            previous.id(), previous.objectType(), previous.properties(),
            previous.validFrom(), validFrom, previous.recordedAt()));
      }
    }
    history.add(new TemporalObject(id, objectType, properties, validFrom, null, recordedAt));
    history.sort(Comparator.comparing(TemporalObject::validFrom));
  }

  /** 查询当前生效版本。 */
  public TemporalObject current(String id) {
    return asOf(id, Instant.now());
  }

  /**
   * 按业务时刻回溯。
   *
   * @param id 对象 id
   * @param instant 业务时刻
   * @return 该时刻生效的版本
   * @throws TemporalConflictException 对象不存在或该时刻无版本
   */
  public TemporalObject asOf(String id, Instant instant) {
    Optional<TemporalObject> found = versions.getOrDefault(id, List.of()).stream()
        .filter(version -> !version.validFrom().isAfter(instant))
        .filter(version -> version.validTo() == null || version.validTo().isAfter(instant))
        .findFirst();
    return found.orElseThrow(() -> new TemporalConflictException(
        "对象 " + id + " 在 " + instant + " 无生效版本"));
  }
}
