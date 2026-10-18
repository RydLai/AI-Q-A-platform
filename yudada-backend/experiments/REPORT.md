# RAG 分片、召回与结构化出题实验

实验日期：2026-10-16。以下数值来自真实 Qwen / 在线 Milvus 调用。固定合成语料不是生产业务规则。

## 结论与当前配置

- 新上传资料采用 **400 字符 / 50 字符重叠**。该组在本次测试中保持完整证据覆盖，上下文更短；50 并非经过所有重叠比例搜索后得到的全局最优值。
- 向量召回最多 **20 段**，按用户和 READY 文档过滤后，调用在线 **qwen3-rerank**，默认取 **3 段**。出题时随题数增加，最多取 8 段；上下文总计不超过 6000 字符。
- 不启用 rerank 或 rerank 故障时，至少保留向量排序前 **5 段**。直接缩小到 3 段在调参集上有漏召回。
- 保留归一化向量分数下限 **0.65**。提高到 0.85 可以挡住本测试的负例，但会丢失正例，不作为默认拒答机制。
- 新的 RAG 出题默认 **temperature=0.0**、top_p=0.8。此次小样本没有证明 0.2 或 0.7 更好；选择 0 是控制随机性的工程默认值。问答旧路径仍用 0.05，PDF 原有出题仍是独立链路。
- 原始模型输出由 **JSON Schema + 严格解析 + 业务/证据校验 + 至多一次重新生成**处理。成功接口返回 Java DTO 序列化的 JSON 对象；不合格结果返回业务错误，不作为题目发布。

## 测试设计

12 份合成中文平台手册，20 个问题：调参集 12 个可回答问题、2 个不可回答问题；保留集 4 个可回答问题、2 个不可回答问题。包含旧版/新版、其他平台的相似规则、多处证据与不在资料中的信息。

实际使用项目的 LangChain4j 0.35 recursive splitter，导出 4 组共 136 段；向量为 text-embedding-v3 的 1024 维，查询使用 query 类型。分片配置为 400/50、800/0、800/100、1200/150；top-k 为 3/5/8；分数阈值为 0.55/0.65/0.75/0.80/0.85。缓存每次向量检索前 20 个结果，离线计算不同 k/阈值，不为每组重复发出相同检索。

参数选择仅使用调参集；保留集用于复验。语料 SHA-256：`9e37dc4161215543b4bf9c9a425002752a8f22f92be0dc1e108432dea9f31f49`。请求模型为 qwen-plus（服务端别名，未来版本可能变化），没有把一次运行当成统计显著性结论。

分片参数是上限，不是固定窗口。实际分片统计如下；800/0、800/100 和 1200/150 恰好都按原语料段落得到相同片段，因此本测试不能区分这三组的优劣。400/50 组相邻 52 对片段中，11 对存在连续重叠，最大 50 字符；并非每对都重叠 50 字符。

| 请求分片/重叠上限 | 实际片段数 | 平均字符 | 最大片段字符 |
| --- | ---: | ---: | ---: |
| 400-50 | 64 | 246 | 394 |
| 800-0 | 24 | 639 | 687 |
| 800-100 | 24 | 639 | 687 |
| 1200-150 | 24 | 639 | 687 |

标注采用问题所需的连续证据原文：每个问题的证据召回率取所需证据被覆盖的比例，再按问题平均；完整命中比例要求该问题所有证据均被覆盖。MRR 是第一个命中完整证据片段的倒数排名；片段精确率按包含标注证据的片段计算。上下文字符数平均包含正例和负例。

## 分片与召回结果

调参集，分数阈值 0.65：

| 策略 | 证据召回率 | 完整命中问题 | MRR | 片段精确率 | 平均上下文字符 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 400-50，向量 top-5 | 100.0% | 100.0% | 0.854 | 30.0% | 1239 |
| 800-0，向量 top-5 | 100.0% | 100.0% | 1.000 | 21.7% | 3253 |
| 800-100，向量 top-5 | 100.0% | 100.0% | 1.000 | 21.7% | 3253 |
| 1200-150，向量 top-5 | 100.0% | 100.0% | 1.000 | 21.7% | 3253 |
| 400/50，向量 top-3 | 91.7% | 91.7% | 0.833 | 47.2% | 681 |
| 400/50，向量 20 → rerank 3 | 100.0% | 100.0% | 1.000 | 50.0% | 773 |

保留集复验：

| 策略 | 证据召回率 | 完整命中问题 | MRR | 片段精确率 | 平均上下文字符 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 原 800/100，向量 top-5 | 100.0% | 100.0% | 1.000 | 25.0% | 3202 |
| 400/50，向量 top-5 | 100.0% | 100.0% | 1.000 | 50.0% | 1179 |
| 400/50，向量 20 → rerank 3 | 100.0% | 100.0% | 1.000 | 83.3% | 757 |

向量检索延迟（选中分片、20 个查询）：平均 96 ms，P95 149 ms；额外 rerank 延迟平均 193 ms，P95 232 ms。这是该次 Node REST 客户端的网络观测，不是生产负载测试或 Java 接口 SLA。

rerank 的作用是优先排列少量有用片段，在此测试中可让 top-3 保持完整证据；若延迟/调用次数优先，可设置 RAG_RERANK_ENABLED=false，回退向量 top-5。在线 rerank 不要求在 2GB 服务器加载模型。

## 相似度阈值与无依据问题

LangChain4j Milvus 0.35 将 cosine 映射为 `(cosine + 1) / 2`；0.65 不是 65% 的答案正确率，也不是原始 cosine=0.65。

| 400/50 向量 top-5，调参集 | 证据召回率 | 不可回答问题仍进入生成的比例 |
| --- | ---: | ---: |
| 阈值 0.55 | 100.0% | 100.0% |
| 阈值 0.65 | 100.0% | 100.0% |
| 阈值 0.75 | 100.0% | 100.0% |
| 阈值 0.8 | 100.0% | 100.0% |
| 阈值 0.85 | 91.7% | 0.0% |

“负例进入生成”只说明找到主题相近的片段，不等于模型编造答案。提高阈值会误拒正常问题，因此仍需模型的 grounded=false，以及服务端引用、证据和正确答案校验。rerank 得分用于同一请求内排序，不当作跨请求统一的置信度阈值。

## temperature 与 JSON 对照

第一轮：固定两个检索任务的上下文，每次要求 2 道题；三种 temperature × 三种格式 × 两个任务，共 18 次。模型都返回了可解析 JSON，但其中一个狭窄的单事实主题出现正确选项对原文增加前缀、同一事实换说法重复出题，未通过业务校验。没有因格式正确而放行。

| temperature | 请求格式 | JSON 语法通过 | 首轮业务校验通过 |
| --- | --- | ---: | ---: |
| 0 | prompt | 2/2 | 1/2 |
| 0 | json_object | 2/2 | 1/2 |
| 0 | json_schema | 2/2 | 1/2 |
| 0.2 | prompt | 2/2 | 1/2 |
| 0.2 | json_object | 2/2 | 1/2 |
| 0.2 | json_schema | 2/2 | 1/2 |
| 0.7 | prompt | 2/2 | 1/2 |
| 0.7 | json_object | 2/2 | 1/2 |
| 0.7 | json_schema | 2/2 | 1/2 |

第二轮调用实际生产 KnowledgeQuestionGenerator：明确逐字复制证据、禁止相同证据和答案重复、使用 JSON Schema，并准备校验失败后最多重试一次。两个主题各包含两个独立事实，以免把“单事实强行出两题”混入温度比较。

| temperature | 合格题目结果 | 实际模型调用数 |
| --- | ---: | ---: |
| 0 | 2/2 | 2 |
| 0.2 | 2/2 | 2 |
| 0.7 | 2/2 | 2 |

第二轮六次均首轮通过；重试分支由可控回归测试覆盖。另外真实调用验证了资料不含数据库密码时返回 grounded=false。两轮主题和提示约束不同，提升不能单独归因于 JSON Schema 或 temperature。

## 怎样保证接口中的题目 JSON

1. 模型请求显式发送 response_format=json_schema、strict=true；可配置为 json_object，但仍保留服务端全部校验。
2. 响应 finish_reason 必须为 stop；截断、拒绝或异常响应不当作完整题目解析。
3. Jackson 严格解析完整字符串，拒绝 Markdown、尾随内容、重复键、额外/缺失字段和类型强制转换。
4. 校验题数；每题四个选项 A/B/C/D；score 必须是整数 0/1，恰好一个为 1；题干与选项有效且不重复。
5. citations 只能引用当前用户检索出的真实资料；evidence 必须逐字出现在所引用片段；正确选项 value 必须是 evidence 的连续子串。
6. 拒绝同一证据与正确答案重复出题；校验失败最多按具体规则重新生成一次，仍失败返回业务错误。
7. Controller 明确 produces=application/json，避免不带 Accept 头时被内容协商成 XML；返回 QuestionsResult DTO，questions 是数组，不是 JSON 字符串套字符串。

这些规则保证成功响应的语法、结构及上述可检查约束。它们不证明题干语义一定正确、干扰项一定具有教学价值，也不能完整检测同义改写重复；正式题库仍应审核题目。

## 接口与配置

POST /api/knowledge/questions，需要登录。请求：

```json
{"question":"青岚平台2026版的文档上传规范","count":3,"documentIds":[]}
```

documentIds 为空时使用本人全部可用资料。响应为 `{code,data,message}`；data 中有 grounded、message、questions、sources。完整合成资料示例见 results/example-question-response.json。前端“知识库问答”页已增加题数、生成题目 JSON 与复制按钮。

公开 application.yml 支持 RAG_CHUNK_SIZE、RAG_CHUNK_OVERLAP、RAG_CANDIDATE_K、RAG_TOP_K、RAG_MIN_SCORE、RAG_MAX_CONTEXT_CHARS、RAG_RERANK_ENABLED、RAG_RERANK_MODEL、RAG_TEMPERATURE、RAG_JSON_FORMAT。旧文档的向量不自动改写；新分片参数只作用于新入库。同内容重复上传会复用旧记录，要应用新分片，需保留原文件后删除旧记录并重新上传。

## 复现与产物

- node experiments/build-fixture.cjs：生成固定语料。
- 使用项目 Maven 依赖的完整 classpath 和 Java 17 源文件运行器执行 experiments/ExportRagChunks.java，参数为 experiments/fixture.json、.local/eval-chunks.json。实际分片器与生产一致。
- 设置 QWEN_API_KEY、MILVUS_URI、MILVUS_TOKEN（从私有环境注入，勿提交），运行 node experiments/run-rag-eval.cjs。需要已有兼容结构的 ai_quiz_rag_v1 集合，或设置 MILVUS_COLLECTION。
- RUN_RAG_SMOKE=true、QWEN_API_KEY 等有效环境下运行 mvn -Dtest=RagQuestionCloudTest,RagCloudSmokeTest test：实际生产生成校验，以及 SDK/检索/出题 Controller 序列化联调；目录和登录用户由测试替身提供，不依赖 MySQL 或 Redis。
- node experiments/summarize.cjs：从原始结果生成本报告。
- results/latest.json：1200 条参数组合/问题评估、rerank 与首轮生成输出；results/retrieval.csv：聚合指标；results/production-generation.json：第二轮生产生成结果。
- 本轮实验使用随机 ownerUserId 隔离，finally 删除本轮向量并检查为空；清理结果：true。没有修改真实用户资料。前后端未启动。
- 最终构建验证：73 项后端回归、12 项前端回归通过，后端 package 与前端 build 通过；真实 SDK / MVC 出题链路和生产生成实验均通过。

限制：仅 20 个合成问题、其中保留集只有 4 个正例；语料偏规则与事实查找，不覆盖长教材推理、表格、公式或 OCR。分片与召回参数可配置，真实教材应补充人工标注问题和证据后再复验。

## 官方依据

- [Qwen 结构化输出](https://help.aliyun.com/zh/model-studio/qwen-structured-output)
- [Qwen 文本重排](https://help.aliyun.com/zh/model-studio/text-rerank-api)
- [LangChain4j 0.35 Milvus 分数映射](https://raw.githubusercontent.com/langchain4j/langchain4j/0.35.0/langchain4j-milvus/src/main/java/dev/langchain4j/store/embedding/milvus/Mapper.java)
