# 示例应用数据

2026-10-16 已导入当前恢复后的 `yudada` 数据库，所有应用归属已有的 `admin` 账号，审核状态为通过，评分方式为自定义。

| 应用 ID | 应用 | 类型 | 题目数 | 评分规则数 |
| --- | --- | --- | --- | --- |
| 900000001 | Java 基础闯关 | 知识答题 | 8 | 3 |
| 900000002 | MySQL 基础挑战 | 知识答题 | 8 | 3 |
| 900000003 | Web 前端小测验 | 知识答题 | 8 | 3 |
| 900000004 | 计算机网络入门 | 知识答题 | 6 | 3 |
| 900000005 | Python 入门练习 | 知识答题 | 6 | 3 |
| 900000006 | 数据结构与算法起步 | 知识答题 | 6 | 3 |
| 900000007 | 你的任务推进风格 | 风格测评 | 6 | 4 |
| 900000008 | 你的学习偏好 | 风格测评 | 6 | 4 |
| 合计 | 8 个应用 |  | 54 | 26 |

每个知识题有四个选项，一个正确选项计 1 分，其他选项计 0 分。评分档位按满分的 80%、60% 向上取整和 0 分设置。测评按实际选择的属性计数，相同最高计数按规则 ID 顺序匹配。每个应用有一条包含整套题目的 `question` 记录，因此数据库新增 8 条题目集合记录。

## 数据与导入入口

- [完整数据](D:/Java/websoft/yudada/yudada/yudada-backend/sql/demo-apps.json)：应用、题目、选项和评分规则。
- [导入程序](D:/Java/websoft/yudada/yudada/yudada-backend/scripts/ImportDemoApps.java)：先校验数据与管理员账号，再在同一事务中插入配套记录；失败时回滚。
- [封面目录](D:/Java/websoft/yudada/yudada/yudada-frontend/public/demo-apps)：8 张本地 SVG 封面，可随前端部署。

导入程序需要 MySQL Connector/J 和 Gson，接收 `YUDADA_DB_URL`、`YUDADA_DB_USER`、`YUDADA_DB_PASSWORD` 环境变量，执行形式为 `ImportDemoApps.java <demo-apps.json路径> --apply`。当前电脑的运行入口保存在 Git 忽略的 `yudada-backend/.local/import-demo-apps.cjs`，在后端目录执行 `node .local/import-demo-apps.cjs`，通过已打开的 SSH 隧道连接本地 13306。程序读取本机私有配置，不在命令行或日志打印凭据。

使用固定的示例应用、题目和评分规则编号，已存在且归属和名称相符的完整示例应用会跳过；编号冲突、应用改名或缺少配套数据会停止并回滚本次导入。已实际重复执行验证，第二次新增数为 0、跳过 8 个应用。

## 实际验证

- 首页分页接口返回 8 个示例应用，均可公开查询。
- 8 个题目接口共返回 54 道题，匿名响应不包含 `score/result` 答案字段。
- 8 张封面均返回 HTTP 200，类型为 `image/svg+xml`。
- Canal 已同步 8 条题目集合到 ES；通过后端搜索“Java”能命中 Java 示例应用。
- 评分规则在数据库事务内按数量检查；未调用付费 AI，也未添加模拟用户作答记录。

刷新 [平台首页](http://localhost:8080/) 即可浏览；登录后可以答题，`admin` 可以编辑题目和评分规则。
