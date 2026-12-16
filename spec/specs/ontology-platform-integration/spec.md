# ontology-platform-integration

## ADDED Requirements

### Requirement: 数据留在原系统，平台只做语义映射

系统 MUST NOT 要求把企业全部业务数据迁移进平台存储。平台 SHALL 通过 Connector 与 Data Mapping 在原有数据之上建立统一语义访问。PostgreSQL 是平台的元数据核心存储，但不是全量业务数据的唯一归宿。

#### Scenario: 只映射不迁移

- **WHEN** 接入一个已有的 CRM 数据库
- **THEN** 平台记录连接信息与字段映射，业务数据仍保留在原库，查询通过映射翻译为对原库的访问

### Requirement: Connector 遵守统一接口

所有连接器 MUST 实现同一接口：`connect`、`disconnect`、`testConnection`、`discoverSchemas`、`getSchema`、`readData`、`executeQuery`、`getCapabilities`、`getHealthStatus`。新增数据源类型 MUST 通过新增 Adapter 实现，不得修改本体核心代码。

#### Scenario: 接入新数据源不需改核心

- **WHEN** 需要新增一个 Oracle 连接器
- **THEN** 只需新增一个 `OntologyConnector` 实现并注册，`ontology-core` 与运行时无需改动

#### Scenario: 连接健康可见

- **WHEN** 数据源网络中断
- **THEN** `getHealthStatus` 返回不可用及原因，依赖该源的查询返回明确错误而非空结果

### Requirement: V1.0 支持四类连接器

系统 SHALL 在 V1.0 提供 PostgreSQL、MySQL、REST API、CSV/Excel Importer 四类连接器。

#### Scenario: 四类连接器均可连通测试

- **WHEN** 分别为四类数据源配置连接并执行 `testConnection`
- **THEN** 成功时返回可用与数据库版本信息，失败时返回可定位的错误原因（网络、鉴权、库不存在等）

### Requirement: Data Mapping 支持完整字段级转换

映射 SHALL 支持字段类型转换、枚举转换、默认值、数据清洗、主键识别与自定义转换规则。

#### Scenario: 类型与枚举转换

- **WHEN** 源字段 `payment_status` 为字符 `'1'/'0'`，目标属性为枚举 `PAID/UNPAID`
- **THEN** 映射按配置转换，遇到无法识别的值时记录为映射错误而非静默丢弃

#### Scenario: 默认值补齐

- **WHEN** 源字段为空且映射配置了默认值
- **THEN** 目标属性取默认值，并在证据中标注「来源为空，已使用默认值」

### Requirement: Identity Resolution 解决跨系统同一实体识别

系统 MUST 提供 Identity Resolution，为每个对象分配稳定的平台内部标识，并维护其与各外部系统标识的映射关系。

#### Scenario: 同一客户不被拆成两个

- **WHEN** CRM 的 `customer_id = C001` 与 ERP 的 `customer_code = KH-2024-001` 实为同一客户
- **THEN** 平台识别为同一 `Customer` 实例，内部标识唯一，两条外部身份均记录在该标识下

#### Scenario: 不同客户不被错误合并

- **WHEN** 两条记录的匹配特征相似但权威标识不同
- **THEN** 系统不自动合并，进入人工确认队列，并展示匹配依据与置信度

#### Scenario: 合并可回溯可拆分

- **WHEN** 已合并的两个对象被判定为误合并
- **THEN** 可拆回原始状态，合并前后的映射链完整保留

### Requirement: 支持三种数据接入模式

系统 SHALL 支持 Virtual Query（实时查）、Scheduled Sync（周期同步）、CDC/Event（变更驱动）。V1.0 MUST 至少完成数据库直连、基础同步与映射测试，CDC 与事件机制 MAY 延后。

#### Scenario: 实时查询外部系统

- **WHEN** 用户查询一个 Virtual Query 模式的对象
- **THEN** 平台实时翻译为对外部系统的查询并返回，结果中标注「实时，未缓存」

#### Scenario: 周期同步任务

- **WHEN** 配置每 15 分钟同步一次
- **THEN** 任务按周期执行，每次记录同步行数、失败行数与耗时；失败时保留上次成功的数据快照

### Requirement: Data Profiling 与 Data Quality 必须可查

系统 SHALL 提供数据剖析与质量检查：主键是否存在、字段类型是否匹配、空值、重复、枚举合法性、映射成功率、同步异常。

#### Scenario: 映射前先体检

- **WHEN** 用户配置完一组映射
- **THEN** 可执行一次剖析，得到各字段的匹配率、空值率、重复率与不合法枚举样例；平台不应只证明「连上了数据源」
