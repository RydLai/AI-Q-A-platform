# DeepSeek Chat 迁移

## 当前模型职责

| 功能 | 模型/服务 |
| --- | --- |
| 普通 AI 出题、题目修改、资料问答、AI 评分与解析 | `deepseek-flash`，Chat Completions API |
| RAG 题目 JSON 生成 | `deepseek-flash`，Responses API + JSON Schema |
| 文档及查询向量 | Qwen `text-embedding-v3`，1024 维 |
| 文档片段重排 | Qwen `qwen3-rerank` |
| 向量存储 | 现有在线 Milvus 集合，向量和索引无需迁移 |

截至 2026-10-17，官方推荐的 `deepseek-flash` 名称对应 `DeepSeek-V4.1-Flash-1017`。这是由服务商维护的 Flash 系列名称，底层版本可能更新；不表示自动选择全部 DeepSeek 系列中最新或最强的模型。可用能力、底层版本和价格以[官方模型说明](https://api-docs.deepseek.com/zh-cn/quick_start/pricing/)为准。历史 Qwen 实验结果保留作为历史记录，不能当作 DeepSeek 的效果或参数验收结果。

## 配置

公开 YAML 的默认设置：

```yaml
ai:
  chat:
    api-key: '${DEEPSEEK_API_KEY:}'
    model: '${DEEPSEEK_MODEL:deepseek-flash}'
    base-url: '${DEEPSEEK_BASE_URL:https://api.deepseek.com}'
    max-output-tokens: '${DEEPSEEK_MAX_OUTPUT_TOKENS:6000}'
```

本机私有文件 `yudada-backend/.local/application-deepseek.yml` 已被 Git 忽略，并在现有 secrets/AI 配置之后导入。使用该文件保存 Chat Key，或设置 `DEEPSEEK_API_KEY`；`YUDADA_DEEPSEEK_CONFIG` 可指定私有文件绝对路径。配置变更后重启后端。

Qwen Key 继续使用 `knowledge.qwen.api-key` / `QWEN_API_KEY`，仅用于 Embedding 与 Rerank。旧私有配置中的 `knowledge.qwen.model`、`knowledge.qwen.base-url` 不再控制业务 Chat 模型。DeepSeek 与 Qwen Key 分别发送到各自接口。

## 接口适配

- `AIConfig` 保持 LangChain4j `ChatLanguageModel` 接口，改用 `DeepSeekClient` 适配现有出题、修改、问答与评分调用。无需升级当前 LangChain4j 版本。
- 普通文本使用 `POST /chat/completions`，显式设置 `thinking.type=disabled`，使现有 temperature 参数有效。请求不携带 Qwen 的 `enable_thinking` 或旧 `top_p=0.8`。
- RAG 出题使用 `POST /responses`，设置 `reasoning.effort=none`、`text.format.type=json_schema`，发送现有完整题目 Schema。读取 `output[].content[].output_text`，不把推理内容当作答案。
- JSON 仍经过本地严格校验：字段、类型、题数、四个连续选项、唯一正确答案、引用和原文证据。校验不合格最多重新生成一次；该行为可能增加一次付费调用，实验授权时需计入。
- 普通文本须 `finish_reason=stop`；结构化响应须 `status=completed`。空输出、拒答、截断、失败响应均返回明确错误，不将残缺数据保存为题目。
- 客户端无 HTTP 自动重试；401、402、429 返回脱敏提示，异常不包含上游正文或密钥。
- Chat 缺少配置时，在资料问答/出题的付费向量检索前检查并报错；无可用资料时仍无需调用模型。

参考：[Chat Completions](https://api-docs.deepseek.com/zh-cn/api/create-chat-completion/)、[Responses JSON Schema](https://api-docs.deepseek.com/zh-cn/api/create-response/)。

## 验证

离线验证命令：

```powershell
mvn -B -ntp '-Dtest=*RegressionTest' test
mvn -B -ntp '-DskipTests' package
```

`DeepSeekRegressionTest` 使用内存模拟 HTTP 响应，覆盖 Chat 角色、Flash 模型名、思考模式、原生 JSON Schema、截断/空输出/拒答、凭据隔离、LangChain4j 桥接、配置错误及避免提前消耗向量调用。离线测试不访问模型接口。

真实连通性测试 `DeepSeekSmokeTest` 默认跳过。明确获用户许可后，可设置 `RUN_DEEPSEEK_SMOKE=true` 与私有 `DEEPSEEK_API_KEY`，仅运行 `mvn -Dtest=DeepSeekSmokeTest test`：最多两次 DeepSeek 请求，分别测试普通 Chat 和固定合成资料的单题 JSON Schema；不自动重试、不调用 Embedding/Rerank、不上传用户资料。

原完整 RAG 云测试需同时显式开启 `RUN_RAG_SMOKE=true` 与 `RUN_DEEPSEEK_SMOKE=true`，会调用 Qwen Embedding、DeepSeek 和在线 Milvus；不能把上述两次请求许可视为完整 RAG 测试许可。`RagQuestionCloudTest` 也会发起多次生成调用，须单独确认范围。

### 2026-10-17 真实接口验证

用户明确授权最多两次 DeepSeek 调用后，`DeepSeekSmokeTest` 两个用例通过（2 次调用，无重试）：普通 Chat 精确返回 `OK`；固定合成资料生成 1 道原生 JSON Schema 单选题，通过本地题目字段、选项、引用、证据与正确答案校验。每次输出上限 2048 tokens，未调用 Embedding/Rerank，未发送用户资料。此结果证明接口接入和单个合成用例通过，不代表完整 RAG 检索链路或教材出题质量已重新验收。

最终离线回归 **99 项通过**，包含 Spring Bean 装配及独立凭据校验；后端 `package` 构建通过。私有配置可正确解析且被 Git 忽略。前后端继续保持关闭。
