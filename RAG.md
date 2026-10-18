# 知识库问答（RAG）

## 使用

登录后打开导航中的“知识库问答”（`http://localhost:8080/knowledge`）。上传 PDF、Word 或 TXT，等待资料状态变为“可用”，然后提问。勾选资料可以缩小检索范围，不勾选则检索本人全部可用资料。回答下方展示编号引用及对应原文；证据不足时返回没有足够依据。

输入出题主题和题数后点击“生成题目 JSON”，可得到带答案、出处与证据的单选题，并复制 JSON。该入口为检索后出题；原“AI 创建应用”的全文文档出题仍是另一条链路。

单份文件不超过 10MB，提取后不超过 60000 字符，每人最多 50 份。只支持包含可复制文本的文档，不提供 OCR。上传内容会发送到已配置的 Qwen 向量接口和在线 Milvus；提问时命中的片段会发送到 Qwen 重排接口与 DeepSeek 问答/出题接口。

2026-10-17 已将业务 Chat 切换为 `deepseek-flash`。Embedding、Rerank 和 Milvus 保持原配置，详见 [DeepSeek 迁移说明](D:/Java/websoft/yudada/yudada/DEEPSEEK.md)。下方 2026-10-16 验收及原 RAG 参数实验是迁移前的历史记录。

## 本机配置

后端工作目录设为 `yudada-backend`。本机私有文件 `.local/application-ai.yml` 已被 Git 忽略，用于覆盖 AI 设置；密钥不放入前端或公开 YAML。可按以下模板填写，或使用对应环境变量：

```yaml
knowledge:
  enabled: '${KNOWLEDGE_ENABLED:true}'
  qwen:
    api-key: '${QWEN_API_KEY:}'
  milvus:
    uri: '${MILVUS_URI:https://in03-f2505f5568c8176.serverless.ali-cn-hangzhou.cloud.zilliz.com.cn}'
    token: '${MILVUS_TOKEN:}'
    collection-name: '${MILVUS_COLLECTION:ai_quiz_rag_v1}'
```

当前本机 Token 继续从 `.local/application-secrets.yml` 读取。`application-ai.yml` 后加载，可只覆盖启用状态、Qwen Key、URI 和集合名。`YUDADA_AI_CONFIG` 可改为该文件的绝对路径。配置改动需要重启后端。

Chat 使用独立的 `DEEPSEEK_API_KEY`、`DEEPSEEK_MODEL`（默认 `deepseek-flash`）与 `DEEPSEEK_BASE_URL`。本机 `.local/application-deepseek.yml` 最后导入并保存 Chat 私有配置；Qwen Key 继续用于向量和重排。

本机通过 SSH 隧道访问远端 MySQL、Redis；3306 已被本机 MySQL 占用时使用 `scripts/connect-dependencies.ps1 -MySqlPort 13306`，启动后端前设置 `$env:DB_PORT='13306'`。Milvus 直接访问在线集群，无需在 2GB 服务器安装向量库或 RocketMQ。

### 数据表

先对当前数据库执行 `yudada-backend/sql/rag_schema.sql`，再启动后端，让 ShardingSphere 加载新表元数据。新环境的完整建表脚本 `sql/create_table.sql` 也包含该表。迁移只新增 `knowledge_document`，不修改用户、应用和答题数据。

可使用 MySQL 客户端执行 SQL，或给 `YUDADA_DB_URL`、`YUDADA_DB_USER`、`YUDADA_DB_PASSWORD` 设置正确环境变量，使用 Java 17 源文件运行器和 MySQL Connector/J 运行 `scripts/ApplyRagSchema.java sql/rag_schema.sql`。不在命令行参数中传密码。

## 实现

1. Tika 提取文本，递归分片的字符上限默认为 400，重叠上限为 50；实际片段长度和重叠由段落、句子边界决定。新参数只对新入库生效，同内容重复上传仍复用旧记录。
2. Qwen `text-embedding-v3` 生成 1024 维向量，每次至多 10 段，避免旧 SDK 内部批次超过接口限制。
3. 在线 Milvus 使用 `AUTOINDEX`、`COSINE`、强一致读写；集合为 `ai_quiz_rag_v1`，与旧试验集合分开。已有集合必须匹配该模型、维度、索引和字段结构。
4. MySQL 保存文件名、摘要、所属用户和处理状态；Milvus 保存片段与用户/文档编号。重复的成功上传复用原记录。整份文档成功入库后才变为 `READY`，失败时尝试清理残留向量，并标记 `FAILED`。
5. 检索使用查询类型向量，默认召回最多 20 段、归一化分数下限 0.65。Milvus 过滤条件同时包含当前用户和 MySQL 中可用的文档编号，结果返回后再次校验所属用户和文档状态。在线 qwen3-rerank 重排后默认取 3 段；出题随题数增加最多取 8 段，上下文上限 6000 字符。重排关闭或故障时至少回退向量前 5 段。
6. DeepSeek 只接收当前问题和命中资料，返回回答及引用编号。服务端核验引用存在且出现在回答中，前端使用文本插值显示回答与原文。引用校验不等同于对模型每句话的事实证明，使用时仍应查看原文。
7. 删除先标记 `DELETING`，移除对应用户/文档的向量，再删除目录记录。失败可重试；非 `READY` 文档不参与问答。进程异常留下的处理中或失败记录可删除后重新上传。
8. RAG 出题默认 temperature=0.0，使用 DeepSeek Responses API 的 JSON Schema 输出模式，并显式关闭思考模式使 temperature 有效。服务端严格检查 JSON 语法、字段类型、题数、四个连续选项、唯一正确答案和引用；证据必须来自引用原文，正确选项必须为证据的连续子串，相同证据和答案不得重复出题。校验失败最多重新生成一次，仍失败则返回错误。接口明确返回 application/json，题目为数组，不是拼接的 JSON 字符串。

参数对照、原始指标、方法限制及配置项见 [RAG 实验报告](D:/Java/websoft/yudada/yudada/yudada-backend/experiments/REPORT.md)。本轮仅使用固定合成资料，不能证明所有教材上的最佳参数；题目语义与干扰项质量仍需审核。

知识库操作沿用用户配额（默认每分钟 10 次、每天 200 次）和按用户加锁。重复上传、无可用文档时不调用模型。模型和向量库延迟初始化，外部服务异常不会阻止普通 CRUD 启动。日志不记录知识库请求正文或登录/注册密码。

## 接口

均需登录 Cookie，路径前缀 `/api/knowledge`，返回标准 `{code,data,message}`。

| 方法与路径 | 输入 | 作用 |
| --- | --- | --- |
| `GET /status` | 无 | 配置状态，不调用付费模型，不声称实际连通 |
| `POST /check` | 无 | 实际检查向量模型、向量检索和问答模型，消耗一次配额 |
| `GET /documents` | 无 | 本人的资料目录 |
| `POST /add` | multipart `file` | 上传并返回资料状态 |
| `POST /ask` | JSON `{question,documentIds:[]}` | 检索问答；空数组代表本人全部可用资料 |
| `POST /questions` | JSON `{question,count:3,documentIds:[]}` | 将 question 作为出题主题，生成 1–10 道带证据的单选题 JSON |
| `POST /delete` | JSON `{documentId}` | 删除本人资料和向量 |

## 当前迁移验证（2026-10-17）

DeepSeek 迁移后 99 项离线后端回归及后端构建通过。用户授权的两次真实请求分别验证了普通 Chat 与固定合成资料的单题 JSON Schema 生成，均通过；未重新执行完整 RAG 云端检索或参数实验。配置及测试范围见 [DeepSeek 迁移说明](D:/Java/websoft/yudada/yudada/DEEPSEEK.md)。

## 迁移前验证记录

- `mvn -B -ntp "-Dtest=*RegressionTest" test`：73 项后端回归通过，包含知识库、题目 JSON、重排回退和响应类型测试。
- `npm run test:regression`：12 项前端回归通过。
- `npm run build` 与后端 `package`：通过。
- `RUN_RAG_SMOKE=true`、有效 `QWEN_API_KEY`、`MILVUS_URI`、`MILVUS_TOKEN` 下运行 `mvn -B -ntp -Dtest=RagCloudSmokeTest test`：真实云端 SDK 的向量生成、写入、检索、用户过滤、删除及 Qwen 问答响应已通过。默认跳过该付费外部测试；临时测试文档用随机编号并在结束时清理。
- 同一云端测试中的第二个用例实际执行 `KnowledgeService` 的文本解析、上传、检索、回答引用校验及删除，验证回答包含资料中的演示代码；该用例使用内存模拟的目录和配额，不代表 MySQL、Redis 或 HTTP 接口验收已完成。
- 后续该云端用例还验证了 MVC 出题接口确实返回 JSON；新增 `RagQuestionCloudTest` 用真实模型完成三档温度的 6 次生产生成校验及资料不足拒答。实验不依赖服务器数据库，未重新启动前后端。

### 2026-10-16 平台联调验收

已通过 SSH 隧道对服务器 MySQL 执行新表迁移，并启动本机前后端完成实际验收：

- 匿名访问知识库接口返回未登录；登录后能够读写本人资料目录。
- TXT 文件上传后状态为 `READY`；相同内容重复上传返回原资料编号。
- 平台问答接口返回测试资料中的演示代码 `ZXQ-7149`，同时返回真实资料编号和引用原文。
- 第二个账号看不到第一账号的资料，指定他人资料提问或删除均被拒绝；无资料时不生成有依据的回答。
- 对资料未提供的信息，接口返回无足够依据，不返回编造的资料出处。
- 浏览器中实际完成登录、文件选择上传、勾选资料、提问；页面正确显示回答、编号引用及原文，无浏览器错误。
- 删除资料后目录为空；三个临时账号和全部测试文档已清理。未修改管理员账号或密码。

验收后前后端保持关闭。后续运行仍需先建立 SSH 隧道，再启动后端和前端；入口为 `/knowledge`。

## 参考

- [LangChain4j RAG](https://docs.langchain4j.dev/tutorials/rag/)
- [阿里云文本向量接口](https://www.alibabacloud.com/help/en/model-studio/embedding)
- [Zilliz Cloud 连接集群](https://docs.zilliz.com/docs/connect-to-serving-cluster)
