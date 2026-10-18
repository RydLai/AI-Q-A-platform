# AI 智能答题应用平台

支持创建和分享答题应用、配置题目与评分规则、ES 全站搜索、AI 文档出题、知识库检索问答、热点知识闯关、在线答题及测评结果展示，包含管理员审核和后台管理功能。

## 项目组成

- [前端](D:/Java/websoft/yudada/yudada/yudada-frontend/README.md)：Vue 3、TypeScript、Vue Router、Pinia、Arco Design。
- [后端](D:/Java/websoft/yudada/yudada/yudada-backend/README.md)：Java 8、Spring Boot、MyBatis-Plus、ShardingSphere。
- 基础依赖：MySQL、Redis、Elasticsearch / IK、Canal；Chat 使用 DeepSeek，向量与重排使用通义千问，按需接入 Milvus 和 COS。

## 本机访问

- [平台首页](http://localhost:8080/)
- [后端接口文档](http://localhost:8101/api/doc.html)

本机运行依赖服务器的 SSH 隧道，启动和配置方法见 [依赖恢复记录](D:/Java/websoft/yudada/yudada/SERVER_RECOVERY.md)。

## 项目资料

- [问题目录与修复记录](D:/Java/websoft/yudada/yudada/FIXES.md)
- [示例应用数据](D:/Java/websoft/yudada/yudada/yudada-backend/sql/DEMO_DATA.md)
- [知识库问答说明与配置](D:/Java/websoft/yudada/yudada/RAG.md)
- [DeepSeek Chat 配置与迁移](D:/Java/websoft/yudada/yudada/DEEPSEEK.md)
- [全站搜索设计、配置与验证](D:/Java/websoft/yudada/yudada/SEARCH.md)
- [热点知识闯关说明](D:/Java/websoft/yudada/yudada/HOTSPOT.md)
- [RAG 参数实验与题目 JSON 校验](D:/Java/websoft/yudada/yudada/yudada-backend/experiments/REPORT.md)
