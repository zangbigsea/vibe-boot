# VibeBoot API 契约、格式与文件安全规范

> 本规范用于确保所有业务模块对外暴露的 REST 接口在路径风格、参数命名、时间/金额格式、错误码语义、幂等状态流转及文件导入导出安全上保持完全一致。

---

## 1. REST URL 与动作命名规范

1. **资源路径约定**：统一前缀 `/api/<module>/<resources>`，全小写英文、多词用连字符 `-` 分隔（资源名推荐复数，如 `/api/sample/orders`、`/api/system/audit-logs`）。
2. **禁止 RPC 混搭路由**：严禁出现 `/api/order/getOrderList`、`/api/order/doSave` 等动词型路径，必须使用标准 HTTP 动词表达动作：
   - 分页查询：`GET /api/<module>/<resources>`
   - 查询详情：`GET /api/<module>/<resources>/{id}`
   - 新增记录：`POST /api/<module>/<resources>`
   - 全量更新：`PUT /api/<module>/<resources>/{id}`
   - 局部状态流转：`PATCH /api/<module>/<resources>/{id}/<action>`（如 `/approve`、`/cancel`）
   - 逻辑删除：`DELETE /api/<module>/<resources>/{id}`
   - 批量删除：`POST /api/<module>/<resources>/batch-delete`（请求体传 `ids` 列表）

---

## 2. 分页、筛选与排序契约

1. **统一分页查询参数**：
   - `page`：页码，从 `1` 开始，默认值 `1`。
   - `size`：每页条数，默认值 `10`，服务端强制上限 `100`。
   - `keyword`：模糊检索关键字（可选）。
   - `sortBy` / `sortDir`：动态排序字段与方向（`asc` / `desc`），如支持动态排序必须走白名单字段映射，严禁直接把前端传入字段名拼接进 SQL。
2. **统一分页响应包装**：所有分页列表接口必须返回 `R<PageResult<XxxVO>>`（含 `records`、`total`、`page`、`size`）。

---

## 3. JSON 字段与数据格式统一规范

1. **字段命名**：JSON 请求体与响应体统一使用小驼峰（`camelCase`）。
2. **日期与时间格式（强制统一）**：
   - 纯日期字段：统一 **`yyyy-MM-dd`**（Java `LocalDate`，前端选择器 `value-format="YYYY-MM-DD"`）。
   - 日期时间字段：统一 **`yyyy-MM-dd HH:mm:ss`**（Java `LocalDateTime`，时区 `Asia/Shanghai`，前端选择器 `value-format="YYYY-MM-DD HH:mm:ss"`）。
   - 后端由 `core/common/JacksonConfig` 全局强制序列化，**严禁返回带 `T`、微秒/纳秒的 ISO 字符串或毫秒时间戳**。
3. **金额与数值精度**：
   - 后端使用 `BigDecimal`（保留 2 位小数），严禁使用 `float`/`double` 传输或计算金额。
4. **枚举与状态值**：
   - 对外契约统一使用全大写下划线英文编码（如 `PENDING`、`CONFIRMED`、`ACTIVE`、`DISABLED`），禁止部分模块用数字 `"1"`/`"2"`、部分用英文单词混用。

---

## 4. 错误码分段与排障提示规范

1. **HTTP 状态码与业务错误码对齐**：
   - `40001`（HTTP 400）：参数校验失败或格式错误
   - `40100`（HTTP 401）：未登录或令牌失效
   - `40300`（HTTP 403）：无菜单权限、无操作权限或触发数据范围越权
   - `40400`（HTTP 404）：目标记录不存在或已删除
   - `40900`（HTTP 409）：唯一键冲突或业务状态不允许当前操作
   - `50000`（HTTP 500）：服务端未预期内部异常
2. **错误消息安全边界**：
   - `message` 字段面向最终用户，使用清晰中文说明原因（如“订单编号已存在”）。
   - `hint` 字段仅提供安全排障指引，**严禁泄露 SQL 语句、数据库表名、堆栈路径或系统密钥**。

---

## 5. 幂等性、状态流转与文件安全

1. **幂等与状态机校验**：
   - 重复执行 `DELETE /{id}` 应保持语义安全或返回明确的 `404`/`ok` 约定；并发创建必须依赖数据库唯一索引兜底防重。
   - 涉及审核、取消、关闭等状态变更接口，必须在服务端校验**前置状态是否允许转换**（如 `COMPLETED` 订单不可再取消），不允许直接由前端传目标状态覆盖。
2. **文件上传安全（如业务模块接入上传）**：
   - 必须校验文件扩展名与 MIME 类型白名单（禁止 `.jsp`/`.exe`/`.sh`/`.html` 等可执行或脚本文件）。
   - 强制限制单文件大小上限。
   - 服务端生成随机 UUID 文件名存储，**严禁直接使用用户上传的原始路径或文件名**（防目录穿越 `../` 漏洞）。
3. **文件下载与报表导出**：
   - 必须通过流式输出并设置最大导出行数上限（防 OOM），文件下载响应统一设置 `Content-Disposition: attachment` 与标准 `Content-Type`。
