# 问题目录与修复记录

> 2026-10-16 启动验证：前端 `http://localhost:8080/`、本机后端 `http://localhost:8101/api` 已启动。应用列表返回 `code=0`，匿名登录状态返回 `40100`，接口文档和 CORS 预检返回 HTTP 200。MySQL、Redis、Canal 已连接，ES 集群为 green。本机 3306 被占用，本次 SSH 数据库转发使用 13306，通过后端进程环境变量 `DB_PORT=13306` 指定。修正 H2 为 runtime 依赖，使 ShardingSphere Standalone 元数据驱动进入可执行 JAR；SSH 脚本提示改为 ASCII，兼容 Windows PowerShell 5 的文件编码。该次验证未调用付费 AI、未创建业务数据；下面保留 2026-10-14 的代码修复及回归记录。

2026-10-14。对应原始 [代码检查报告](D:/Java/websoft/yudada/PROJECT_REVIEW.md) 的 12 类问题。以下记录的是本地代码修复；没有部署后端，没有调用真实 AI，也没有向恢复后的服务器写入业务数据。

## 问题目录

| 编号 | 问题 | 解决方案及主要入口 | 状态 |
| --- | --- | --- | --- |
| 01 / P1 | 自定义评分错配题目、重复统计，低分落入最高档 | 逐题使用 `choices[i]`，校验答案数量、选项和题目结构；最低门槛作为兜底。统一使用 [ScoringDataService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/ScoringDataService.java) 和 [ScoringResults](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/scoring/ScoringResults.java)。 | 已修复 |
| 02 / P1 | 可以给他人应用新增内容，一个应用出现多份有效题目 | [AppAccessService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/AppAccessService.java) 统一作者/管理员权限；[ContentWriteService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/ContentWriteService.java) 在 Redis 锁内提交事务，新建时拒绝第二份题目。兼容旧重复数据，查询和评分均按 `createTime DESC, id DESC` 取最新集合。 | 已修复 |
| 03 / P1 | 所有用户共享 PDF AI 对话记忆 | [AIConfig](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/config/AIConfig.java) 采用无对话记忆的独立调用；生成带完整文档，修改带当前题目，不保存其他请求的上下文。 | 已修复 |
| 04 / P1 | 付费接口未鉴权，草稿未绑定用户，没有配额 | PDF 全部入口、AI 出题、评分和知识库入库检查登录；题目 AI 生成检查应用作者。 [ExamDraftService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/ExamDraftService.java) 按用户隔离草稿，30 分钟过期；[AiRequestLimiter](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/AiRequestLimiter.java) 使用原子 Redis 计数，默认每用户每分钟 10 次、每天 200 次。知识库文档带 `ownerUserId` 元数据，上传限制为 10MB。 | 已修复 |
| 05 / P1 | 答案详情与分页泄露他人作答，普通题目响应暴露答案 | 答案详情/编辑/删除限本人或管理员；普通分页强制当前用户。 [QuestionServiceImpl](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/impl/QuestionServiceImpl.java) 为普通访问者移除选项 `score/result`，作者和管理员保留编辑所需信息。ES 只索引题干和选项文本，公开搜索过滤审核状态。 | 已修复 |
| 06 / P2 | PDF 保存后的应用没有评分规则 | [ExamPersistenceService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/ExamPersistenceService.java) 同时生成题目、默认评分档位；阈值为满分的 80%、60% 向上取整及 0，重复阈值合并。文档题目限定为单选、一个正确选项。默认使用自定义评分；未填写应用描述时补默认描述。 | 已修复 |
| 07 / P2 | 多次写入可留下半成品，重复提交、编辑后结果不一致 | PDF 多表保存位于独立 Service 的事务中，预先分配应用编号保证草稿重复保存幂等。 [AnswerSubmissionService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/AnswerSubmissionService.java) 先评分再完整写入；评分失败不落库。接收前端提交编号，重复成功请求直接返回已有结果；编辑答案重新评分，检查写入结果。AI 调用期间不占用数据库事务。 | 已修复 |
| 08 / P2 | 固定锁期限、锁失败空结果、旧缓存、无效温度与不完整 AI 输入 | [ResourceLockService](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/service/ResourceLockService.java) 使用 watchdog 自动续期，抢锁失败返回业务错误。 [AiScoringSupport](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/scoring/AiScoringSupport.java) 用完整应用/题目/规则/选择快照生成缓存键，最多 1000 条、5 分钟失效，只缓存有效结果。温度参数实际传入模型；AI 测评收到实际选项文字；得分类分数与档位由 Java 决定，AI 负责评价。 | 已修复 |
| 09 / P2 | 绕过审核，封号或降权后旧会话仍可操作 | 首页服务端强制仅列出审核通过应用；详情、题目、搜索、答题统一检查审核状态，作者/管理员可预览草稿。修改题目/评分后普通作者的应用重新进入审核。登录及有效会话检查拒绝封禁用户；管理员判断读取当前数据库角色。 | 已修复 |
| 10 / P2 | Canal 异常后永久停止，丢失更新时间，无重建入口 | [CanalClient](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/java/com/yupi/yudada/job/CanalClient.java) 异常后按 1–30 秒退避重连，恢复未确认批次，成功处理后才 ACK，空批次不 ACK。保留 `updateTime`，逻辑删除时删除索引文档，应用关闭时中断线程。新增管理员状态/重建接口，重建与同步共用锁；索引配置为 1 分片、0 副本。 | 已修复 |
| 11 / P2 | 重复导航、搜索/分享失效、空题目崩溃、提交锁死、HTML 注入和无效图标 | 路由采用返回式守卫，先安装 Pinia；创建/编辑页面要求登录。首页搜索绑定关键词，分享复制链接。 [DoAnswerPage](D:/Java/websoft/yudada/yudada/yudada-frontend/src/views/answer/DoAnswerPage.vue) 处理空题目、校验完整答案、失败复位、复用提交编号。[AiAddAppPage](D:/Java/websoft/yudada/yudada/yudada-frontend/src/views/add/AiAddAppPage.vue) 使用文本渲染、正确图标、用户专属草稿缓存，恢复时向服务器验证草稿；保存和修改有互斥状态。SSE 携带登录 Cookie，收到 `done` 后关闭，界面明确为“生成后逐题推送”。页面改为按需加载。 | 已修复 |
| 12 / P2 | 明文凭据、公网/root 配置、MQ 残留、Mapper 包名和本机编译目标冲突 | [application.yml](D:/Java/websoft/yudada/yudada/yudada-backend/src/main/resources/application.yml) 改为环境变量、回环地址和 `yudada_app`。现有凭据存入 Git 忽略的 `.local/application-secrets.yml`，保留本机运行能力并支持环境变量覆盖。测试凭据改为环境变量，外部集成测试显式启用。删除 RocketMQ 配置与废弃消费者。修正 Mapper XML namespace 和收藏查询参数名。项目 `.mvn/maven.config` 固定 Java 8 编译目标。 | 代码已修复；历史凭据轮换待外部操作 |

## 验证

新增 [后端回归测试目录](D:/Java/websoft/yudada/yudada/yudada-backend/src/test/java/com/yupi/yudada/regression) 与 [前端交互回归测试](D:/Java/websoft/yudada/yudada/yudada-frontend/tests/regression.test.cjs)，测试均可独立运行。

| 检查 | 结果与范围 |
| --- | --- |
| 后端 `mvn.cmd -B -ntp "-Dtest=*RegressionTest" test` | 44 个测试通过；四种评分策略、权限、答案隐私、封禁/降权、缓存、锁、草稿隔离、重复提交、重评分、Canal 重连与转换、YAML 解析和 XML 绑定。 |
| PDF 事务回滚测试 | 使用 H2 和真实 Spring 事务代理；题目或评分保存失败时，应用和前序写入均回滚；成功保存有默认规则。该测试未连接 MySQL。 |
| 前端 `npm run test:regression` | 6 个测试通过；直接执行 Vue 组件脚本，检查空题目、失败重试保留编号、未答完不提交、登录路由、站内跳转和首页搜索。未启动真实浏览器。 |
| 前端 `npm run build` | 生产构建通过，IconBot 告警消失；仍有 Arco 公共依赖资源体积和 Browserslist 数据陈旧告警。 |
| 后端编译 | Maven 测试阶段已编译通过；使用项目内 Java 8 配置，无需修改全局 Maven settings。 |
| `git diff --check` 与凭据检查 | 检查当前改动的空白格式和凭据引用；私有配置被 Git 忽略。 |

已有需要真实外部服务的测试用 `RUN_EXTERNAL_TESTS=true` 显式启用，且仍需单独配置测试库、模型与向量库凭据。上面的回归命令不会执行这些测试。没有把编译、H2 或 mock 测试当作 MySQL/Redis/ES/Qwen/Milvus 联调通过。

## 本机运行与实际验收

1. 在单独的 PowerShell 窗口执行 [connect-dependencies.ps1](D:/Java/websoft/yudada/yudada/yudada-backend/scripts/connect-dependencies.ps1)，在终端输入 SSH 密码，保持隧道窗口打开。默认转发 MySQL 3306、Redis 6379、ES 9200、Canal 11111。端口被占用时使用脚本参数，并同步修改对应环境变量。
2. 从 `yudada-backend` 目录运行后端，让 `.local/application-secrets.yml` 被加载。IDE 工作目录也设为后端目录；其他工作目录可设置 `YUDADA_LOCAL_CONFIG` 指向私有配置绝对路径。该文件包含现有凭据，不应提交或共享。
3. 前端默认连接 `http://localhost:8101`，可用 `VUE_APP_API_BASE_URL` 修改。默认 CORS 允许 `http://localhost:8080` 和 `http://127.0.0.1:8080`；浏览器前后端应使用同一个主机名，保持 Cookie 会话可用。
4. Milvus 知识库默认关闭；需要时配置 `MILVUS_URI`、`MILVUS_TOKEN`、`MILVUS_COLLECTION`、`QWEN_API_KEY` 并设置 `KNOWLEDGE_ENABLED=true`。COS 需要实际的存储桶与凭据。没有配置外部 AI 或 COS 时，基础 CRUD 不会因为模型/对象存储初始化而失败；调用相应功能会提示配置缺失。
5. 管理员登录后可调用 `GET /api/question_es/sync/status` 查看连接状态、失败次数和上次成功批次；`POST /api/question_es/rebuild` 根据 MySQL 全量重建题目索引，每批 200 条。重建期间搜索可能暂时少数据。恢复后的库为空，不会凭空恢复旧题目。
6. 实际验收按“注册登录 → 创建应用/文档生成 → 编辑题目与评分 → 管理员审核 → 作答 → 重试/查看自己的结果 → 搜索同步”完成。还需在第三方控制台轮换历史暴露的 Qwen/Milvus 等凭据，再更新本机私有配置；本次未重写 Git 历史，已提交过的凭据不会因修改当前文件而从历史消失。

详细依赖恢复状态见 [SERVER_RECOVERY.md](D:/Java/websoft/yudada/yudada/SERVER_RECOVERY.md)。

## 方案参考与功能边界

独立 AI 调用不保留 `ChatMemory`，避免单例服务把多个请求放入同一对话；参考 [LangChain4j AI Services](https://docs.langchain4j.dev/tutorials/ai-services/)。

模型调用和内容修改使用不指定固定租期的锁，由 watchdog 续期；参考 [Redisson Locks and Synchronizers](https://redisson.pro/docs/data-and-services/locks-and-synchronizers/index.html)。

PDF 事务入口位于独立 Service，通过 Spring 代理调用，避免同类内部调用绕过事务；参考 [Spring 事务注解](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html)。

前端守卫直接返回放行、登录跳转或无权限页面，结束一次导航判断；参考 [Vue Router 导航守卫](https://router.vuejs.org/guide/advanced/navigation-guards.html)。

原报告另外提到的功能边界仍保留：SSE 是完成生成后逐题推送；题目 ES 搜索仍是后端接口，没有增加独立的前端题库搜索页面。帖子/点赞/收藏是遗留模板模块，本次修正了 XML 绑定，没有扩展这些模块的产品流程。

## 2026-10-16：补齐 RAG

新增知识库页面、资料目录、上传/删除、按用户与可用文档过滤的向量检索，以及带编号出处的 Qwen 回答。修复在线 Milvus 索引配置、查询向量类型及向量接口批次限制；外部连接延迟初始化。凭据继续保存在 Git 忽略的本机配置中，知识库与登录请求正文不进入请求日志。

新增 14 项后端与 4 项前端回归；当前合计 58 项后端、10 项前端回归通过。真实 Qwen/Milvus SDK 测试已通过；服务器新表迁移、平台 HTTP 接口及浏览器上传问答验收已完成，跨账号隔离和证据不足处理正常。三个临时账号和测试资料已清理，前后端保持关闭。详情和使用限制见 [RAG.md](D:/Java/websoft/yudada/yudada/RAG.md)。

## 2026-10-16：RAG 参数实验与结构化出题

完成 12 份合成资料、20 个问题的真实云端对照，比较 4 组分片、3 档 top-k、5 档阈值、在线重排和三档温度。根据调参集采用新分片上限 400/50、召回 20 后在线重排取 3；保留集复验仍覆盖全部标注证据。新增 `/api/knowledge/questions` 和前端“生成题目 JSON”，使用原生 JSON Schema、严格解析、题目/答案/出处校验和一次有界重新生成；修复未指定 JSON 响应类型时可能返回 XML 的风险。

当前为 73 项后端与 12 项前端回归通过，前后端构建通过；新生成链路真实云端及 MVC 序列化测试通过。测试向量已清理，前后端未启动。具体指标、参数边界和复现方法见 [实验报告](D:/Java/websoft/yudada/yudada/yudada-backend/experiments/REPORT.md)。
