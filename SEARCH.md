# 全站搜索

## 使用

导航栏进入“全站搜索”，或在首页搜索框输入关键词。搜索范围支持“全部 / 应用 / 题目”；搜索题目会返回所属应用，同一应用只显示一次，附相关题目摘要并可跳转详情。无需登录即可搜索已审核通过的应用。

此功能使用 Elasticsearch，和知识库的 Milvus 向量召回互相独立，搜索不会调用大模型、Embedding 或 Rerank API。

## 查询流程

1. 校验关键词（1–80 字符）、范围和每页数量（1–20）。
2. 在 `site_app_search` 别名上打开 2 分钟 PIT，固定当前搜索快照。
3. ES 过滤审核状态、删除标记，并使用 BM25 排序：应用名称权重 6、简介 2、题目标题 3、题目正文 1。精确应用名和连续短语额外加分。
4. 中文使用 IK 分词；应用名称和题目标题增加 2–3 字符 N-gram 索引，支持“程基”匹配“编程基础”。英文拼写容错使用 `AUTO` 编辑距离，固定首字符，最多扩展 24 个词项。题目选项文字也可通过分词检索。不是任意错字都能匹配，单字搜索主要依靠 IK。
5. 按 `_score DESC, appId DESC` 排序，每次取一页加一条判断是否还有下一页。后续用 `search_after`，不使用深层 `from/size`。游标包含全部排序值（含 PIT 的 `_shard_doc`），并用 HMAC 签名绑定关键词、范围、每页数量和有效期。
6. **仅批量查询当前页应用**，从 MySQL 再检查审核/删除状态，并批量补充作者；撤销审核或删除的旧索引结果不会返回。不会先查询全站已审核应用 ID 再传给 ES。
7. 返回应用信息、命中范围和最多两段纯文本题目摘要。前端使用文本插值，不使用 `v-html`。索引不保存选项分数、测评属性、评分规则或原始题目 JSON。

由于 ES 是近实时索引，编辑到搜索生效通常需要后台任务及一次刷新；故障期间会延迟。PIT 中题目摘要保持快照内容，应用信息由 MySQL 当前值补充。索引总数最多精确统计到 1 万，超过阈值或本页有过期结果时返回 `totalExact=false`。页面因此显示约数；被二次过滤的一页可能少于请求数量，仍可继续加载。

## 索引与同步

- 一个应用一个文档，题目取 `createTime DESC, id DESC` 的最新未删除题目记录；该记录本身包含整份题目列表。历史版本不参与搜索。
- 映射：`yudada-backend/src/main/resources/search-index.json`。物理索引名为 `site_app_search_v1_<时间戳>_<随机后缀>`，1 主分片、0 副本、1 秒刷新，适配当前小内存单节点。0 副本意味着没有 ES 节点级冗余，数据源为 MySQL，可重建。
- 应用新增、编辑、审核、删除，以及题目新增、编辑、删除，会通过 `AppServiceImpl` / `QuestionServiceImpl` 在**同一个 MySQL 事务**写入 `search_index_task`。登记失败会回滚业务写入。
- 每秒后台处理最多 50 个应用，Bulk 更新/删除 ES 文档。成功后按 `appId + version` 确认任务，避免并发编辑被旧任务确认；失败保留任务，30 秒后重试，整体依赖异常退避 10 秒。
- 使用现有 Redis 分布式锁协调重建和增量同步，不需要 RocketMQ。
- 首次启动检测不到别名时，后台自动建索引。管理员可手动重建：按应用主键每批 100 条扫描，构建新索引，全部成功后原子切换别名；失败不切换。变更任务继续保留供切换后同步。旧索引 15 分钟后自动清理，保留时间超过 PIT 生命周期。
- 原 `question` 索引与 `/question_es/*` 接口继续兼容。Canal 客户端现订阅 `yudada\.(question|app)`，同时向新同步队列登记事件。**当前项目接口写入以事务任务为可靠同步途径。** 绕过服务直接执行 SQL 或以后新增批量写入路径，需要登记任务、重建，或确认 Canal 服务端的 `canal.instance.filter.regex` 同样覆盖 `yudada\.(question|app)`；仅修改客户端订阅不能作为服务端配置已更新的证明。

## 数据库迁移和配置

当前服务器已经执行迁移，新增 `search_index_task`，并为 `question` 增加 `(appId,isDelete,createTime,id)` 索引。其他环境在启动后端前执行：

```powershell
# 在后端目录；以下变量应通过本地私有配置注入，不要提交密码。
$env:YUDADA_DB_URL = 'jdbc:mysql://127.0.0.1:13306/yudada?useSSL=false&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
$env:YUDADA_DB_USER = 'yudada_app'
# 设置 YUDADA_DB_PASSWORD 后，用 Java 17+ 源文件模式和自己的 Connector/J 路径执行：
java --class-path '<mysql-connector-j.jar>' scripts/ApplySearchSchema.java sql/search_schema.sql
```

迁移脚本可重复执行；新建数据库的 `sql/create_table.sql` 也已包含表和索引。迁移后再启动后端，让 ShardingSphere 加载新表元数据。

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `SEARCH_ALIAS` | `site_app_search` | ES 别名；只允许小写字母、数字、下划线，首位为字母 |
| `SEARCH_SYNC_ENABLED` | `true` | 后台初始化、增量同步及旧索引清理 |
| `SEARCH_CURSOR_SECRET` | 进程内随机值 | 至少 32 字符；多后端实例应配置相同私密值。未配置时重启会使旧游标失效 |

沿用现有 `ES_URI / ES_USERNAME / ES_PASSWORD`、MySQL、Redis 配置和 SSH 隧道。本机 MySQL 转发为 13306 时设置 `DB_PORT=13306`。无需增加服务器常驻服务。

## 接口

| 接口 | 权限 | 说明 |
| --- | --- | --- |
| `POST /api/search/apps` | 公开 | `{searchText,scope:"all"或"app"或"question",pageSize:12,cursor?:string}` |
| `POST /api/search/close` | 公开 | `{cursor}`，释放合法游标的 PIT；结束搜索时后端自动释放，无主动关闭也会超时 |
| `POST /api/search/rebuild` | 管理员 | 全量重建并切换别名 |
| `GET /api/search/status` | 管理员 | 同步开关、最近成功时间、错误类型及待处理任务数 |

返回数据：`records[{app,matchedIn,questionSnippets}],total,totalExact,hasMore,nextCursor,tookMs`。项目将 Long 序列化为字符串；前端保留 ID 原值，数量用 `Number()` 转换。过期游标需要重新搜索。

## 验证与规模边界

- 后端回归覆盖：索引字段脱敏、非法输入、范围查询、游标签名/过期/大整数、MySQL 状态复核、任务版本确认、部分失败重试、重建失败，以及业务写入与任务写入的事务回滚。
- 前端回归覆盖：首页搜索跳转、快速切换关键词的旧响应处理、游标加载去重、切换范围、失败重试。
- 真实依赖联调及独立合成数据实验：`yudada-backend/src/test/java/com/yupi/yudada/service/SiteSearchIntegrationTest.java`，结果记录见 `yudada-backend/experiments/site-search/results.json`。
- 只有显式设置 `RUN_SEARCH_INTEGRATION=true` 才执行真实依赖测试。该测试不调用任何模型 API；会创建并最终清理测试应用和独立 ES 测试索引。普通回归命令为 `mvn -Dtest=*RegressionTest test`。
- 1.2 万条短文档实验用于验证搜索逻辑和突破 1 万条分页限制，不能证明 2 GB 服务器能承载百万级数据或生产并发。更大数据量需要按真实题目长度、并发和同步吞吐压测后调整内存、分片及部署规格。

### 2026-10-17 实测

ES 7.17.29、堆 256 MB，单客户端通过 SSH 隧道访问，独立索引中写入 12,000 个合成应用文档，每个包含 3 条题目和选项文字。每个关键词查询 15 次，统计 Java 客户端到 ES 的完整往返时间，包含网络，**不包含平台接口的 MySQL 补充查询**。15 次样本的 P95 取最高样本，仅作为有限对照，不是稳定的生产延迟承诺。

| 查询 | 用途 | P50 | P95 |
| --- | --- | --- | --- |
| `Java` | 应用名称 / 题目分词 | 174 ms | 353 ms |
| `程基` | 中文片段 | 85 ms | 127 ms |
| `二叉树` | 题目内容 | 121 ms | 220 ms |
| `Jvaa` | 英文相邻字符输错 | 111 ms | 162 ms |
| 无匹配词 | 空结果 | 42 ms | 97 ms |

Bulk 构建耗时 25.8 秒；以每页 20 条连续遍历，取得 **12,000 个唯一应用 ID，无重复或遗漏**，遍历耗时 48.8 秒，跨过 10,000 条默认结果窗口。临时应用、题目和测试索引已清理；正式搜索索引保留 8 个现有示例应用，ES 集群状态为 green。原始结果见 `experiments/site-search/results.json`，功能检查见同目录 `functional-results.json`。

验收结果：后端 **88 项回归测试**、**2 项真实依赖测试**、前端 **15 项回归测试**通过，前后端构建通过。浏览器验证了题目搜索“下标”命中 Java 和数据结构应用，并成功跳转到数据结构应用详情。检索日志隐藏关键词与游标参数。最终 MySQL 临时应用/题目数量均为 0，搜索任务积压及失败任务均为 0；验收用前后端进程已关闭，SSH 依赖隧道保留。本次模型 API 调用次数为 0。

![题目搜索验收](D:/Java/websoft/yudada/yudada/yudada-backend/experiments/site-search/search-page.jpg)

实现依据：[Elastic 7.17 分页与 PIT](https://www.elastic.co/guide/en/elasticsearch/reference/7.17/paginate-search-results.html)、[N-gram tokenizer](https://www.elastic.co/guide/en/elasticsearch/reference/7.17/analysis-ngram-tokenizer.html)、[Fuzzy query](https://www.elastic.co/guide/en/elasticsearch/reference/7.17/query-dsl-fuzzy-query.html)。
