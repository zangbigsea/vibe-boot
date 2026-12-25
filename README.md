# VibeBoot — AI-Native Java 单体应用脚手架

**简体中文** | [English](./README.en.md)

面向 **Vibe Coding（AI 协作开发）** 与中小团队的轻量级 Java 单体脚手架：**零运维一键启动**、**底座冻结保护**、**4 文件垂直切片业务扩展**、**自动化架构护栏**。

---

## 核心特性

1. **零配置一键启动**：默认内嵌 H2 数据库（MySQL 兼容模式）+ Caffeine 本地内存缓存 + Flyway 自动建表与演示数据，无需本地安装 MySQL/Redis 即可 30 秒跑起来。
2. **底座冻结 + 业务垂直切片隔离**：
   - `backend/src/main/java/io/vibeboot/core/**` 与 `web/src/core/**` 为冻结底座，承载登录、RBAC 权限、`@DataScope` 行级数据权限、字典、审计日志等核心能力。
   - `backend/src/main/java/io/vibeboot/modules/<biz>/` 与 `web/src/modules/<biz>/` 为业务扩展区，一个业务只需 **Entity + Repository + Controller + ModuleSpec** 4 个文件即可完成后端接入。
3. **菜单与权限代码声明自动注册**：实现 `ModuleSpec` 接口后，系统启动自动幂等同步菜单与按钮权限并授权给超级管理员，无需手写易冲突的菜单 SQL ID。
4. **可执行 AI 规范与自动化护栏**：内置 `AGENTS.md`、`ai/skills/` 与 ArchUnit 架构测试，确保业务层不破坏底座、不漏加权限注解、统一接口返回包装。
5. **纯数据库低代码报表 & BI 分析引擎**：
   - 内置 **BI 设计中心**，提供「数据集管理」（`/bi-design/datasets`）、「报表管理」（`/bi-design/reports`）与「看板管理」（`/bi-design/dashboards`），支持在线表/字段元数据探测、安全只读 SQL、三栏 12 栅格可视化编排、浅色/深色大屏模式、跨组件联动筛选、带参下钻、版本发布回滚与流式 `.xlsx` / CSV 导出。
   - 后端 `BiSqlGuard` 与 `SafeQueryEngine` 基于 JSqlParser AST 强校验拦截非法 SQL 与敏感表，并在运行态自动注入行级 `@DataScope` 数据权限。
6. **生产级底座套件（P0 已就绪）**：
   - **个人中心与密码安全**：右上角个人菜单支持修改资料与原密校验改密；用户管理支持管理员重置密码。
   - **统一安全文件服务**：内置 `core/file`（扩展名白名单、魔数签名校验、防路径穿越、UUID 命名、SHA-256 摘要、`nosniff` 流式下载）与通用上传组件 `VbFileUpload.vue` 及「文件管理」页面（`/system/files`）。
   - **通用业务 Excel 导入/导出**：内置 `core/excel`（模板下载、带行号错误明细的批量导入、防公式注入流式导出），并在「示例订单管理」提供完整参考实现。
   - **动态系统参数与登录锁定**：内置 `sys_config`（`/system/configs`），支持站点标题/副标题、行为验证码开关、密码最小长度、连续失败锁定阈值与时长实时生效，并在用户管理提供锁定状态徽章与一键解锁。
   - **在线会话与登录安全日志**：内置「在线会话」（`/system/sessions`，脱敏令牌摘要、终端环境解析、防自踢与一键强制下线）及「登录日志」（`/system/login-logs`，覆盖登录成功/失败/锁定拦截/主动退出/强制下线全链路审计闭环）。
   - **Docker 一键生产部署**：提供 `application-prod.yml`、`Actuator /actuator/health` 探针、`Dockerfile`、`web/Dockerfile`、`deploy/nginx.conf` 与 `docker-compose.yml`。

---

## 技术栈

- **后端**：Java 17+ / Spring Boot 3.4 / Spring Data JPA / Flyway / Sa-Token / SpringDoc OpenAPI / H2 (dev) / MySQL & PostgreSQL (prod) / ArchUnit
- **前端**：Vue 3 / TypeScript / Vite / Element Plus / Pinia / Vue Router / ECharts / Axios

---

## 3 分钟极速启动

### 环境要求
- **JDK 17+**（如默认 `JAVA_HOME` 为 JDK 8，启动脚本会自动尝试探测本机 JDK 17/21）
- **Maven 3.9+**
- **Node.js 20+** 与 **npm**

### 一键启动前后端

```powershell
.\scripts\dev.ps1
# 若 Windows 提示“禁止运行脚本”，请改用：
powershell -ExecutionPolicy Bypass -File .\scripts\dev.ps1
```

启动后访问：
- 前端地址：http://localhost:5173
- 后端 API & Swagger 文档：http://localhost:8080/swagger-ui.html
- H2 控制台：http://localhost:8080/h2-console （JDBC URL: `jdbc:h2:file:./.data/vibeboot`，用户名 `sa`，密码为空）

### 演示账号

| 用户名 | 密码 | 角色 | 数据权限范围 |
| :--- | :--- | :--- | :--- |
| `admin` | `admin123` | 超级管理员 (`SUPER_ADMIN`) | 全部数据 (`ALL`) |
| `manager` | `manager123` | 部门经理 (`DEPT_MANAGER`) | 本部门及子部门 (`DEPT_AND_CHILD`) |
| `demo` | `demo123` | 华东业务员 (`SALES_USER`) | 仅本人数据 (`SELF`) |
| `alice` | `alice123` | 华南业务员 (`SALES_USER`) | 仅本人数据 (`SELF`) |
| `bob` | `bob123` | 华北业务员 (`SALES_USER`) | 仅本人数据 (`SELF`) |
| `charlie` | `charlie123` | 西部业务员 (`SALES_USER`) | 仅本人数据 (`SELF`) |
| `analyst` | `analyst123` | 数据分析师 (`BI_ANALYST`) | 全部数据 (`ALL`) |

### 生产环境 Docker Compose 部署

```bash
cp .env.example .env
# 编辑 .env 修改数据库强密码与端口后启动
docker compose up -d --build
```

服务包含 `mysql:8.0`（数据卷持久化）、`backend`（非 root JRE 17 镜像 + `/actuator/health` 探针）与 `web`（Nginx 静态托管 + `/api/` 反向代理）。

---

## 一键自检（AI 写完代码后必跑）

```powershell
.\scripts\verify.ps1
# 若 Windows 提示“禁止运行脚本”，请改用：
powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1
```

该脚本自动执行：
1. 后端编译、ArchUnit 架构护栏校验、Flyway + Hibernate Schema 校验与集成测试 (`mvn test`)
2. 前端 TypeScript 类型检查 (`npm run typecheck`) 与生产构建 (`npm run build`)

---

## 给 AI 的第一句提示词示例

> 请先阅读根目录的 `AGENTS.md` 和 `ai/skills/new-module.md`，参照 `modules/sample` 黄金范例，帮我新增一个“客户跟进记录”模块（含客户名称、跟进方式、跟进内容、下次跟进时间、所属部门与负责人数据权限），并创建对应的 Vue 管理页面，完成后运行 `.\scripts\verify.ps1` 确保全部通过。
