# VibeBoot Java 后台统一编码与安全规范

> VibeBoot Java 后台编码与安全规范（Java 17 + Spring Boot 3.4 + Spring Data JPA + Sa-Token），用于约束所有后端模块保持风格统一、边界清晰与安全可靠。

---

## 1. 命名风格与工程目录

### 1.1 强制规则
1. **禁止随意命名**：严禁使用 `My*` 开头，严禁使用生僻缩写（如 `AbsClass`、`condi`、`Yk*`）、拼音首字母或中英文混拼，更禁止直接使用中文标识符。
2. **类命名风格**：使用大驼峰（`UpperCamelCase`），末尾必须体现职责后缀，POJO 数据传输/视图对象缩写字母全大写（`VO` / `DTO` / `PO` / `Req`）：
   - 抽象基类：`Abstract*`
   - 异常类：`*Exception`
   - 工具类：`*Util`
   - 配置类：`*Config` / `*Configuration`
   - 持久化仓储：`*Repository`
   - 实体类：`*Entity`
   - 控制器：`*Controller`
   - 服务类：`*Service`（如业务模块需拆出独立复杂逻辑时使用）
   - 常量类：`*Constants`
   - 模块声明：`*ModuleSpec`
3. **方法与变量命名**：使用小驼峰（`lowerCamelCase`），布尔变量避免 `is` 前缀（尤其是实体字段）。
4. **常量命名**：全大写字母，单词间下划线分隔（如 `DEFAULT_PAGE_SIZE`、`MAX_PAGE_SIZE`）。
5. **包命名规范**：统一使用小写单数英文单词（如 `controller`、`entity`、`repository`、`config`、`common`、`auth`、`system`、`bi`、`sample`）。
6. **控制器/服务方法动词前缀统一**：
   - 新增/保存：`create*` / `save*`
   - 修改：`update*`
   - 批量操作：`batchSave*` / `batchUpdate*` / `batchDelete*`
   - 查询：`get*`（单条）/ `list*`（列表）/ `query*`（复杂查询）/ `count*`（统计）
   - 删除：`delete*` / `remove*`
7. **控制层路由规范**：
   - 业务接口统一归口在 `/api/<module>/<resources>`，遵循 RESTful 风格（`GET` 查询、`POST` 新增、`PUT` 更新、`DELETE` 删除）。
   - 前端 Vue 视图文件除公共底座外，按业务目录归档并带清晰模块前缀（如 `modules/sample/SampleOrderView.vue`），避免全仓重名文件。

### 1.2 推荐规则
- 常量与变量命名时将表示类型的词放在末尾（如 `startTime`、`workQueue`、`THREAD_COUNT`）。
- 使用设计模式时在类名中体现模式名（如 `*Factory`、`*Strategy`、`*Adapter`）。
- 能力型接口命名为 `-able` 形容词（如 `Exportable`、`Auditable`）。

---

## 2. 常量定义与格式规范

1. **杜绝魔法值（强制）**：禁止在代码中直接硬编码状态字符串、类型数字、分页默认值（`10`）、上限（`100`）等魔法值；通用常量定义在底座常量/枚举类，模块专有常量定义在 `<Biz>Constants` 或枚举中并注明中文含义。
2. **代码格式（强制）**：
   - 采用标准 K&R 大括号风格（左大括号前空格不换行、后换行；`else`/`catch` 紧跟右大括号）。
   - `if`/`for`/`while`/`switch` 关键字与小括号之间加空格，小括号内紧贴字符不加空格；多参数逗号后加空格。
   - 单行注释 `// ` 双斜杠与文字之间保留 **1 个空格**。
3. **方法长度与参数控制（推荐）**：
   - 单个方法正文（不含 Javadoc 注释与空行）**不超过 80 行**，过长逻辑应拆分为语义清晰的私有子方法。
   - 循环嵌套深度**不超过 3 层**。
   - 方法参数超过 **4 个**时，封装为专用 `*Req` / `*DTO`（或 `record`），**禁止使用无类型的 `Map` 透传业务参数**。

---

## 3. OOP 规约与数值类型安全

### 3.1 强制规则
1. 重写父类或接口方法**必须加 `@Override`**；废弃接口**必须加 `@Deprecated`** 并写明替代方案。
2. 包装类型判等（如 `Integer`、`Long`、`String`）必须使用 `Objects.equals(a, b)`，禁止用 `==`。
3. **浮点数与金额精度（强制）**：
   - 禁止使用 `float`/`double` 直接做 `==` 或 `.equals` 等值判断。
   - 金额与高精度计算**必须使用 `BigDecimal`**，且**严禁使用 `new BigDecimal(double)`**（存在精度丢失风险），必须使用 `new BigDecimal("0.1")` 或 `BigDecimal.valueOf(0.1)`。
4. 实体类数值字段必须使用包装类（`Long`、`Integer`、`BigDecimal`、`Boolean`），禁止使用基本类型。
5. 实体与 POJO 禁止同时存在对应同一布尔属性的 `isXxx()` 和 `getXxx()` 方法，且 JPA 实体**禁止使用 Lombok `@Data`**（统一使用 `@Getter @Setter`）。
6. 严控类成员与方法可见性（能 `private` 不 `protected`，能包内不 `public`），严禁将 Servlet 对象（`HttpServletRequest`、`HttpServletResponse`、`HttpSession`）传入 Service 层。
7. **Entity 与 VO/DTO 严格隔离（安全红线）**：
   - **禁止 Controller 层直接将持久化 `Entity` 作为响应体原样返回给前端**（防止意外暴露密码哈希、内部版本号、软删除标记或敏感字段）。
   - 查询接口应转换为专用 `*VO`（或显式字段 `record`），入参应使用专用 `*Req` / `*DTO` 并配合 Bean Validation 校验注解（`@NotBlank`、`@NotNull`、`@DecimalMin` 等）。
8. `try..catch` 块内必须使用 `@Slf4j` 日志组件记录完整异常堆栈或上下文，**严禁使用 `System.out.println` 或 `e.printStackTrace()`**。
9. 状态/类别比对禁止硬编码 `"1"`/`"2"` 等魔数，必须使用枚举或常量；可能为空的参数/返回值必须做空值校验或返回 `Optional`。

### 3.2 推荐规则
- 类内成员顺序：公有/受保护方法 → 私有方法 → Getter/Setter；Getter/Setter 内**禁止包含业务逻辑**。
- 循环体内拼接字符串必须使用 `StringBuilder`。
- IO 流与 POI Workbook 操作必须使用 `try-with-resources` 自动关闭资源。
- 指定 `HashMap` 初始容量时遵循二次幂规律（如预计存 7 条设 `16`）；使用集合/泛型时必须声明具体泛型类型。

---

## 4. 日期时间、集合、并发与控制语句

1. **日期时间（强制）**：
   - **严禁使用 `java.sql.Date`、`java.sql.Time`、`java.sql.Timestamp`**，统一使用 `java.time` API（`LocalDate`、`LocalDateTime`、`Instant`）。
   - **全局序列化格式统一**：纯日期字段（`LocalDate`）统一 **`yyyy-MM-dd`**，日期时间字段（`LocalDateTime`）统一 **`yyyy-MM-dd HH:mm:ss`**（时区 `Asia/Shanghai`），由底座 `core/common/JacksonConfig` 全局强制生效；**严禁接口输出带 `T` 或纳秒的 ISO 字符串**，业务模块禁止擅自覆盖其他格式。
2. **集合处理（推荐）**：谨慎使用 `List.subList`（不可强转为 `ArrayList` 且不可修改原集合）；集合转数组优先使用 `list.toArray(new T[0])`。
3. **并发与线程安全**：
   - 自定义 `ThreadLocal` 必须在 `try-finally` 中 `remove()` 清理，防止线程池内存泄漏。
   - 方法内优先使用局部变量；跨请求共享写操作按场景采用数据库乐观锁/悲观锁、`synchronized` 或分布式锁。
4. **控制语句（强制）**：
   - `switch` 每个 `case` 必须明确终止或注释说明穿透，且**必须包含 `default` 分支**。
   - `if`/`else`/`for`/`while`/`do` 必须使用大括号 `{}`，禁止省略单行括号。
   - 禁止在条件表达式或算术表达式中嵌入赋值语句（如 `if ((a = b) != null)`）。
   - 异常/校验分支优先使用提前返回（Early Return）减少 `else` 嵌套。

---

## 5. 注释规范与控制层注解规范

### 5.1 注释规范（强制）
1. **Javadoc 强制**：所有类、接口、枚举、`record`、实体字段与方法**必须使用 Javadoc 格式（`/** ... */`）编写中文注释**（含 `@param`、`@return`）。
2. **方法内注释**：统一在目标代码**上方另起一行**使用 `// 注释内容` 编写，**禁止行尾注释**。
3. **禁止“半吊子”英文注释**：注释内容统一使用中文，修改代码签名/逻辑时同步更新注释。
4. **待办标记**：使用 `TODO` / `FIXME` 时必须写明标记人、日期与说明；及时清理无用死代码与废配置。

### 5.2 控制层注解与文档规范（强制）
1. 控制器类上的 `@RequestMapping` 及方法上的 `@GetMapping`、`@PostMapping`、`@PutMapping`、`@DeleteMapping` **必须显式填写 `name` 属性**：
   - 类上注明所属模块名称（如 `@RequestMapping(value = "/api/sample/orders", name = "示例订单模块")`）。
   - 方法上注明具体操作名称（如 `@GetMapping(name = "分页查询示例订单")`）。
2. 同时保留 Swagger `@Tag` / `@Operation` 中文描述与 Sa-Token 权限注解（`@SaCheckPermission` / `@SaCheckRole` / `@Anonymous`）。

---

## 6. 安全编码与性能红线（强制）

1. **防 SQL 注入**：任何 JPA Native SQL、`EntityManager` 或 `JdbcTemplate` 查询，**严禁直接字符串拼接用户输入**，必须使用预编译占位符或 `NamedParameterJdbcTemplate` 命名参数绑定；动态表名/列名必须走严格白名单正则校验。
2. **防 N+1 关联查询**：列表或批量导出查询禁止在循环内触发 JPA 懒加载或逐条查询关联表，必须通过 `@EntityGraph`、`JOIN FETCH` 或批量 `IN` 查询后在内存中聚合映射，并屏蔽前端不需要的关联属性。
3. **读写职责分离与禁止无上限查询**：核心业务写操作与领域逻辑必须经强类型 Repository 执行，严禁跨层复用只读聚合/统计组件作为事务数据源；任何业务查询严禁传入 `Integer.MAX_VALUE` 或不设上限拉取全表导致 OOM。
4. **敏感数据最小化披露与脱敏**：
   - 密码、密钥、Token 凭证**绝不允许返回给前端或打印进日志**。
   - 手机号、身份证号、邮箱等个人敏感信息非必要不返回；确需展示必须在服务端做掩码脱敏或标准加密，**严禁仅使用 Base64 编码伪装**。
5. **防水平越权（IDOR）**：
   - 涉及当前用户的数据查询、新增、修改、删除操作，**严禁直接信任前端传入的 `userId`、`username` 或 `deptId`** 作为权限或归属条件。
   - 必须唯一从服务端已认证会话上下文（`CurrentUserService.getCurrentUser()` + `DataScopeSpecs`）提取当前身份及部门数据范围。
6. **列表分页强制兜底（防 OOM / DoS）**：
   - 所有对外暴露的数据列表与报表查询接口，服务端**强制默认 `page = 1, size = 10`**，且强制限制 **`1 <= size <= 100`**。
   - 严禁允许不分页全量返回、负数页容或超大页容量（如 `size=999999`）。
7. **工具类与测试规范**：
   - 优先复用 JDK 标准库或项目已引入的成熟工具库，避免重复造轮子；仅单模块使用的私有方法留在模块内部。
   - 所有测试必须编写在 `src/test/java` 中，严禁在业务类写 `public static void main` 做临时调试。

---

## 7. 事务边界、日志审计与测试基线（举一反三）

1. **事务边界控制**：
   - 只读查询方法（尤其涉及延迟关联集合读取时）标注 `@Transactional(readOnly = true)`。
   - 涉及多表或多步修改的写操作标注 `@Transactional(rollbackFor = Exception.class)`。
   - **严禁在数据库事务内执行外部 HTTP 调用、消息发送或大文件导出等慢 IO 操作**，避免长事务占满数据库连接池。
2. **日志与操作审计脱敏**：
   - 所有新增、修改、删除及状态变更接口必须标注 `@AuditLog("中文操作描述")`。
   - SLF4J 日志输出统一使用 `{}` 占位符（禁止字符串拼接），且**严禁将密码、Token、身份证号、手机号明文写入日志**。
3. **新增业务模块 4 项必测基线**：
   - 每个新业务切片必须在 `src/test/java/io/vibeboot/modules/<biz>/` 下配备集成测试，至少覆盖：
     1. 未登录访问核心接口返回 `401`；
     2. 授权用户完成完整 CRUD 闭环与分页/默认排序校验；
     3. 低权限或 `SELF` 数据范围用户越权访问/修改他人数据返回 `403`；
     4. 必填字段缺失或金额越界等非法请求返回 `400`。
4. **护栏优先原则**：
   - 凡可机器自动验证的规范（包边界隔离、Entity 不泄露、路由 `name` 必填、权限注解完整性、BI Schema 与 H2 试跑），优先沉淀到 `src/test/java/io/vibeboot/guardrails/` 自动化护栏测试中，用确定性校验代替人工记忆。
