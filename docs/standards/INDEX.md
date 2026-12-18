# VibeBoot 工程规范体系总览 (Standards Index)

> 为防止 AI 或多人协作开发时出现“分页不统一、接口风格混搭、SQL 方言冲突、缺少权限/脱敏、前端风格飘移”等问题，VibeBoot 建立了**五大工程规范支柱 + 自动化机器护栏**。

---

## 1. 五大专项规范文档

| 规范文档 | 覆盖范围 | 核心解决的问题 |
| :--- | :--- | :--- |
| [JAVA-STANDARD.md](./JAVA-STANDARD.md) | 命名、OOP、实体/VO 隔离、事务、安全编码、测试基线 | 防止 Entity 泄密、水平越权、N+1、精度丢失、长事务与魔数 |
| [UI-STANDARD.md](./UI-STANDARD.md) | 配色、查询/列表/表单/详情布局、分页、三态、XSS 防护 | 防止每页条数不一致、对齐混乱、按钮缺防连点、外部 CDN 依赖 |
| [API-STANDARD.md](./API-STANDARD.md) | REST 路径、分页参数、日期/枚举 JSON 格式、错误码、文件安全 | 防止 RPC/REST 混搭、时间戳格式混乱、状态机越权、上传漏洞 |
| [DB-STANDARD.md](./DB-STANDARD.md) | 表名与审计列、跨库兼容类型、索引设计、Flyway 演进 | 防止 H2/MySQL 方言冲突、软删除唯一键踩坑、破坏性改表 |
| [BI-STANDARD.md](./BI-STANDARD.md) | 数据集/看板命名、行级数据权限、指标口径、布局与性能保护 | 防止报表越权看全表、SQL 注入、前后端口径不一致、慢查询 |

---

## 2. 按开发任务场景的必读清单

- **新增后端业务模块（Entity / Repository / Controller / ModuleSpec）**：
  1. [JAVA-STANDARD.md](./JAVA-STANDARD.md)
  2. [API-STANDARD.md](./API-STANDARD.md)
  3. [DB-STANDARD.md](./DB-STANDARD.md)
  4. 执行指南：[ai/skills/new-module.md](../../ai/skills/new-module.md)
- **新增前端业务页面（Vue 3 + Element Plus）**：
  1. [UI-STANDARD.md](./UI-STANDARD.md)
  2. [API-STANDARD.md](./API-STANDARD.md)
- **修改表结构 / 新增 Flyway SQL**：
  1. [DB-STANDARD.md](./DB-STANDARD.md)
  2. 执行指南：[ai/skills/db-migration.md](../../ai/skills/db-migration.md)
- **新增声明式报表 / BI 看板**：
  1. [BI-STANDARD.md](./BI-STANDARD.md)
  2. 执行指南：[ai/skills/new-bi-dashboard.md](../../ai/skills/new-bi-dashboard.md)

---

## 3. 已通过自动化护栏“机器兜底”的规则

以下规范无需靠人脑记忆，每次执行 `powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1` 会自动拦截违规：

1. **底座与模块隔离**（`ArchitectureGuardrailTest`）：`core` 不可反向依赖 `modules`，业务模块间不可相互直接引用。
2. **安全注解与统一返回**（`ArchitectureGuardrailTest`）：业务控制器所有接口必须标 `@SaCheckPermission` / `@SaCheckRole` / `@Anonymous`，且必须返回 `R<?>` 或 `ResponseEntity<?>`。
3. **Entity 与 VO 严格分离**（`ArchitectureGuardrailTest`）：所有控制器方法入参和返回值（含泛型内部）严禁直接暴露 JPA `@Entity`。
4. **控制层路由 `name` 属性必填**（`ArchitectureGuardrailTest`）：所有 `@RestController` 类与 HTTP 映射方法必须填写非空 `name`。
5. **实体与表结构严格匹配**（Hibernate `ddl-auto: validate` + Flyway）：SQL 与 Java 实体字段不一致立即启动失败。
6. **BI 配置 Schema 与 H2 试跑**（`BiSchemaGuardrailTest`）：所有 `*.dataset.yml` 与 `*.dashboard.json` 必须通过 JSON Schema 校验且在 H2 上真实查询成功。
7. **前端类型安全检查**（`vue-tsc --noEmit` + `vite build`）：拦截所有 TS 类型漂移与打包错误。
