# 答题平台依赖服务恢复记录

2026-10-16 已通过 SSH 隧道在 Windows 本机启动前后端并验证基础查询。由于本机 MySQL 占用 3306，本次使用本地 13306 转发服务器 3306，后端进程设置 `DB_PORT=13306`。前端为 `http://localhost:8080/`，接口文档为 `http://localhost:8101/api/doc.html`。保持 SSH 隧道窗口打开；该次未调用付费 AI 或创建业务数据。

服务器：`182.92.60.12`（Ubuntu 22.04，约 1.6 GiB 可用物理内存）。

2026-10-12 重置后已恢复：

| 服务 | 版本 | 服务器端口 | 用途 |
| --- | --- | --- | --- |
| MySQL | 8.0.46 | 127.0.0.1:3306 | `yudada` 库、10 张空表、ROW binlog |
| Redis | 6.0.16 | 127.0.0.1:6379 | 答题会话与分布式锁，使用现有项目密码 |
| Elasticsearch | 7.17.29 + IK 7.17.29 | 127.0.0.1:9200 | `question` 索引，1 分片、0 副本 |
| Canal | 1.1.7（Java 11） | 127.0.0.1:11111 | 订阅 `yudada.question` binlog，TCP 直连后端 |

未安装 RocketMQ。服务器另有 2 GiB swap。MySQL 关闭 `performance_schema`，Elasticsearch 堆为 256 MiB，Canal 堆上限为 256 MiB。服务均由 systemd 开机启动：

```bash
systemctl status mysql redis-server elasticsearch canal
curl http://127.0.0.1:9200/_cluster/health?pretty
```

MySQL 应用账号为 `yudada_app`，密码沿用恢复时项目的 ShardingSphere 数据源密码（现已移至本机 Git 忽略的 `.local/application-secrets.yml`）；Canal 使用单独的 `yudada_canal` 账号。不要把 MySQL 或 Redis 端口直接开放到公网。

以后在 Windows 运行后端时，先在单独的 PowerShell 窗口建立 SSH 隧道，并保持窗口打开：

```powershell
ssh -N -o ExitOnForwardFailure=yes -L 3306:127.0.0.1:3306 -L 6379:127.0.0.1:6379 -L 9200:127.0.0.1:9200 -L 11111:127.0.0.1:11111 root@182.92.60.12
```

2026-10-14：项目配置已改为 `127.0.0.1` 和 `yudada_app`，MySQL、Redis 密码保存在 Git 忽略的 `yudada-backend/.local/application-secrets.yml`。从后端目录运行；IDE 的工作目录也应设置为该目录，或用 `YUDADA_LOCAL_CONFIG` 指定私有配置绝对路径。

也可以执行 `yudada-backend/scripts/connect-dependencies.ps1` 建立隧道；脚本支持自定义本地端口。自定义时同步设置 `DB_PORT`、`REDIS_PORT`、`ES_URI` 和 `CANAL_PORT`。

公开配置中知识库默认关闭；本机私有 `application-ai.yml` 已启用知识库，并接入在线 Milvus。Qwen 和 COS 属于外部服务，未配置时不会阻止基础业务启动。2026-10-16 已为知识库创建 MySQL 目录表，并通过在线 Qwen/Milvus、平台接口和浏览器上传问答验收；详见 [RAG.md](D:/Java/websoft/yudada/yudada/RAG.md)。

原服务器无快照或 SQL 备份，原用户、应用、题目和答题记录无法从重置后的磁盘恢复。没有导入 `init_data.sql` 中的演示数据。建议在产生新数据前配置异地 MySQL 备份与云盘快照。
