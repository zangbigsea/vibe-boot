package io.vibeboot.modules.sample;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.auth.DataScopeSpecs;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.excel.BusinessExcelService;
import io.vibeboot.core.excel.ExcelColumn;
import io.vibeboot.core.excel.ExcelImportResult;
import io.vibeboot.core.system.audit.AuditLog;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * 示例销售订单业务控制器（黄金垂直切片范例）：
 * 严格遵循 VO/Req 与 Entity 分离、统一分页排序、权限注解 {@code @SaCheckPermission} 与行级数据权限隔离。
 */
@RestController
@RequestMapping(value = "/api/sample/orders", name = "示例销售订单模块")
@RequiredArgsConstructor
@Tag(name = "示例订单管理", description = "黄金垂直切片范例：销售订单增删改查")
public class SampleOrderController {

    private final SampleOrderRepository repository;
    private final DataScopeSpecs dataScopeSpecs;
    private final CurrentUserService currentUserService;
    private final BusinessExcelService excelService;

    private static final List<ExcelColumn> EXCEL_COLUMNS = List.of(
            new ExcelColumn("订单编号", "orderNo", 18, true, "ORD-2026-901"),
            new ExcelColumn("客户名称", "customerName", 24, true, "示例科技股份有限公司"),
            new ExcelColumn("所属大区", "region", 14, true, "华东"),
            new ExcelColumn("订单金额", "amount", 16, true, "18800.00"),
            new ExcelColumn("订单状态", "status", 14, true, "待处理"),
            new ExcelColumn("下单日期", "orderDate", 16, true, "2026-12-22"),
            new ExcelColumn("备注", "remark", 28, false, "模板导入样例行")
    );

    private static final Map<String, String> REGION_LABEL_MAP = Map.of(
            "EAST", "华东",
            "SOUTH", "华南",
            "NORTH", "华北",
            "WEST", "西部"
    );

    private static final Map<String, String> STATUS_LABEL_MAP = Map.of(
            "PENDING", "待处理",
            "CONFIRMED", "已确认",
            "COMPLETED", "已完成",
            "CANCELLED", "已取消"
    );

    /**
     * 分页查询销售订单列表（默认每页 10 条，按业务下单日期及主键倒序，自动叠加行级数据权限）。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数（默认 10，上限 100）
     * @param keyword 订单编号或客户名称关键字
     * @param status  订单状态筛选
     * @param region  所属大区筛选
     * @return 订单分页视图结果
     */
    @GetMapping(name = "分页查询示例订单")
    @SaCheckPermission("sample:order:list")
    @Operation(summary = "分页查询示例订单列表（自动过滤数据权限）")
    public R<PageResult<SampleOrderVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String region
    ) {
        Specification<SampleOrderEntity> filterSpec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(
                        cb.like(root.get("orderNo"), like),
                        cb.like(root.get("customerName"), like)
                ));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status));
            }
            if (StringUtils.hasText(region)) {
                preds.add(cb.equal(root.get("region"), region));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Specification<SampleOrderEntity> combined = Specification
                .where(dataScopeSpecs.<SampleOrderEntity>forCurrentUser())
                .and(filterSpec);

        Page<SampleOrderEntity> result = repository.findAll(
                combined,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("orderDate"), Sort.Order.desc("id")))
        );
        return R.ok(PageResult.from(result.map(this::toVO)));
    }

    /**
     * 查询单个销售订单详情（校验当前用户数据访问权限）。
     *
     * @param id 订单主键 ID
     * @return 订单视图对象
     */
    @GetMapping(value = "/{id}", name = "查询示例订单详情")
    @SaCheckPermission("sample:order:list")
    @Operation(summary = "查询示例订单详情")
    public R<SampleOrderVO> get(@PathVariable Long id) {
        SampleOrderEntity entity = repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "订单不存在"));
        dataScopeSpecs.assertAccessible(entity);
        return R.ok(toVO(entity));
    }

    /**
     * 新增销售订单，自动填充归属部门与负责人为当前登录用户。
     *
     * @param req 订单保存请求参数
     * @return 新增后的订单视图对象
     */
    @PostMapping(name = "新增示例订单")
    @SaCheckPermission("sample:order:create")
    @AuditLog("新增示例订单")
    @Operation(summary = "新增示例订单")
    public R<SampleOrderVO> create(@Valid @RequestBody SampleOrderSaveReq req) {
        if (repository.existsByOrderNo(req.orderNo().trim())) {
            throw new BizException(ErrorCode.CONFLICT, "订单编号已存在");
        }
        CurrentUser user = currentUserService.getCurrentUser();
        SampleOrderEntity entity = new SampleOrderEntity();
        entity.setOrderNo(req.orderNo().trim());
        entity.setCustomerName(req.customerName().trim());
        entity.setRegion(req.region().trim());
        entity.setAmount(req.amount());
        entity.setStatus(StringUtils.hasText(req.status()) ? req.status().trim() : "PENDING");
        entity.setOrderDate(req.orderDate());
        entity.setRemark(req.remark());
        entity.setDeptId(user.deptId());
        entity.setOwnerId(user.userId());
        return R.ok(toVO(repository.save(entity)));
    }

    /**
     * 修改指定销售订单（仅允许修改当前用户数据权限范围内的记录）。
     *
     * @param id  订单主键 ID
     * @param req 订单更新请求参数
     * @return 更新后的订单视图对象
     */
    @PutMapping(value = "/{id}", name = "修改示例订单")
    @SaCheckPermission("sample:order:update")
    @AuditLog("修改示例订单")
    @Operation(summary = "修改示例订单")
    public R<SampleOrderVO> update(@PathVariable Long id, @Valid @RequestBody SampleOrderSaveReq req) {
        SampleOrderEntity entity = repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "订单不存在"));
        dataScopeSpecs.assertAccessible(entity);

        entity.setCustomerName(req.customerName().trim());
        entity.setRegion(req.region().trim());
        entity.setAmount(req.amount());
        entity.setStatus(req.status().trim());
        entity.setOrderDate(req.orderDate());
        entity.setRemark(req.remark());
        return R.ok(toVO(repository.save(entity)));
    }

    /**
     * 逻辑删除指定销售订单（校验数据权限后设置 {@code deleted=true}）。
     *
     * @param id 订单主键 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除示例订单")
    @SaCheckPermission("sample:order:delete")
    @AuditLog("删除示例订单")
    @Operation(summary = "逻辑删除示例订单")
    public R<Void> delete(@PathVariable Long id) {
        SampleOrderEntity entity = repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "订单不存在"));
        dataScopeSpecs.assertAccessible(entity);
        entity.setDeleted(true);
        repository.save(entity);
        return R.ok();
    }

    /**
     * 下载示例销售订单 Excel 导入模板。
     *
     * @return .xlsx 模板文件流
     */
    @GetMapping(value = "/import-template", name = "下载示例订单导入模板")
    @SaCheckPermission("sample:order:create")
    @Operation(summary = "下载示例订单导入模板")
    public ResponseEntity<byte[]> downloadTemplate() {
        return excelService.exportTemplate("示例订单导入模板.xlsx", "示例订单", EXCEL_COLUMNS);
    }

    /**
     * 按当前筛选条件及行级数据权限流式导出示例销售订单为 Excel 文件。
     *
     * @param keyword 订单编号或客户名称关键字
     * @param status  订单状态筛选
     * @param region  所属大区筛选
     * @return .xlsx 数据文件流
     */
    @GetMapping(value = "/export", name = "导出示例订单")
    @SaCheckPermission("sample:order:list")
    @AuditLog("导出示例订单")
    @Transactional(readOnly = true)
    @Operation(summary = "按筛选条件与数据权限导出示例订单")
    public ResponseEntity<byte[]> exportOrders(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String region
    ) {
        Specification<SampleOrderEntity> combined = Specification
                .where(dataScopeSpecs.<SampleOrderEntity>forCurrentUser())
                .and(buildFilterSpec(keyword, status, region));

        List<SampleOrderEntity> entities = repository.findAll(
                combined,
                Sort.by(Sort.Order.desc("orderDate"), Sort.Order.desc("id"))
        );

        List<Map<String, Object>> rows = entities.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderNo", e.getOrderNo());
            m.put("customerName", e.getCustomerName());
            m.put("region", REGION_LABEL_MAP.getOrDefault(e.getRegion(), e.getRegion()));
            m.put("amount", e.getAmount());
            m.put("status", STATUS_LABEL_MAP.getOrDefault(e.getStatus(), e.getStatus()));
            m.put("orderDate", e.getOrderDate());
            m.put("remark", e.getRemark() != null ? e.getRemark() : "");
            return m;
        }).toList();

        return excelService.exportRows("示例订单数据.xlsx", "示例订单", EXCEL_COLUMNS, rows);
    }

    /**
     * 批量导入示例销售订单 Excel（逐行校验并返回成功数与行号错误明细）。
     *
     * @param file 上传的 .xlsx 文件
     * @return 批量导入结果统计与错误明细
     */
    @PostMapping(value = "/import", name = "批量导入示例订单", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SaCheckPermission("sample:order:create")
    @AuditLog("批量导入示例订单")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "批量导入示例订单")
    public R<ExcelImportResult> importOrders(@RequestPart("file") MultipartFile file) {
        List<BusinessExcelService.ParsedExcelRow> parsedRows =
                excelService.readRows(file, BusinessExcelService.DEFAULT_MAX_IMPORT_ROWS);

        CurrentUser user = currentUserService.getCurrentUser();
        Set<String> seenOrderNos = new HashSet<>();
        List<ExcelImportResult.RowError> errors = new ArrayList<>();
        List<SampleOrderEntity> toSave = new ArrayList<>();

        for (BusinessExcelService.ParsedExcelRow row : parsedRows) {
            Map<String, String> v = row.values();
            String orderNo = v.getOrDefault("订单编号", "").trim();
            String customerName = v.getOrDefault("客户名称", "").trim();
            String regionRaw = v.getOrDefault("所属大区", "").trim();
            String amountRaw = v.getOrDefault("订单金额", "").trim();
            String statusRaw = v.getOrDefault("订单状态", "").trim();
            String dateRaw = v.getOrDefault("下单日期", "").trim();
            String remark = v.getOrDefault("备注", "").trim();

            if (orderNo.isEmpty()) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "订单编号不能为空"));
                continue;
            }
            if (!seenOrderNos.add(orderNo)) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "文件内订单编号重复：" + orderNo));
                continue;
            }
            if (repository.existsByOrderNo(orderNo)) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "订单编号已存在：" + orderNo));
                continue;
            }
            if (customerName.isEmpty()) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "客户名称不能为空"));
                continue;
            }

            String regionCode = resolveDictCode(regionRaw, REGION_LABEL_MAP);
            if (regionCode == null) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "不支持的所属大区：" + regionRaw));
                continue;
            }

            BigDecimal amount;
            try {
                amount = new BigDecimal(amountRaw.replace(",", "").replace("¥", "").trim());
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new NumberFormatException("must be positive");
                }
            } catch (Exception e) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "订单金额须为大于 0 的数字：" + amountRaw));
                continue;
            }

            String statusCode = statusRaw.isEmpty() ? "PENDING" : resolveDictCode(statusRaw, STATUS_LABEL_MAP);
            if (statusCode == null) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "不支持的订单状态：" + statusRaw));
                continue;
            }

            LocalDate orderDate;
            try {
                orderDate = LocalDate.parse(dateRaw);
            } catch (DateTimeParseException e) {
                errors.add(new ExcelImportResult.RowError(row.rowNum(), "下单日期格式须为 yyyy-MM-dd：" + dateRaw));
                continue;
            }

            SampleOrderEntity entity = new SampleOrderEntity();
            entity.setOrderNo(orderNo);
            entity.setCustomerName(customerName);
            entity.setRegion(regionCode);
            entity.setAmount(amount);
            entity.setStatus(statusCode);
            entity.setOrderDate(orderDate);
            entity.setRemark(remark.isEmpty() ? null : remark);
            entity.setDeptId(user.deptId());
            entity.setOwnerId(user.userId());
            toSave.add(entity);
        }

        if (!toSave.isEmpty()) {
            repository.saveAll(toSave);
        }

        return R.ok(new ExcelImportResult(parsedRows.size(), toSave.size(), errors.size(), errors));
    }

    /** 构造复用的列表/导出筛选条件 */
    private Specification<SampleOrderEntity> buildFilterSpec(String keyword, String status, String region) {
        return (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(
                        cb.like(root.get("orderNo"), like),
                        cb.like(root.get("customerName"), like)
                ));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status));
            }
            if (StringUtils.hasText(region)) {
                preds.add(cb.equal(root.get("region"), region));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
    }

    /** 兼容字典编码与中文显示标签解析标准大写编码 */
    private String resolveDictCode(String raw, Map<String, String> codeToLabel) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (codeToLabel.containsKey(upper)) {
            return upper;
        }
        for (Map.Entry<String, String> entry : codeToLabel.entrySet()) {
            if (entry.getValue().equals(raw.trim())) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * 将订单实体转换为对外视图对象（屏蔽软删除与审计操作人等底层字段）。
     */
    private SampleOrderVO toVO(SampleOrderEntity e) {
        return new SampleOrderVO(
                e.getId(),
                e.getOrderNo(),
                e.getCustomerName(),
                e.getRegion(),
                e.getAmount(),
                e.getStatus(),
                e.getOrderDate(),
                e.getRemark(),
                e.getDeptId(),
                e.getOwnerId(),
                e.getCreatedAt()
        );
    }

    /** 新增/修改示例订单请求参数 */
    @Schema(description = "示例订单保存请求")
    public record SampleOrderSaveReq(
            @NotBlank(message = "订单编号不能为空") @Schema(description = "订单编号") String orderNo,
            @NotBlank(message = "客户名称不能为空") @Schema(description = "客户名称") String customerName,
            @NotBlank(message = "所属大区不能为空") @Schema(description = "销售大区") String region,
            @NotNull(message = "订单金额不能为空")
            @DecimalMin(value = "0.01", message = "订单金额必须大于 0")
            @Schema(description = "订单金额（元）") BigDecimal amount,
            @NotBlank(message = "订单状态不能为空") @Schema(description = "订单状态") String status,
            @NotNull(message = "下单日期不能为空") @Schema(description = "下单日期") LocalDate orderDate,
            @Schema(description = "备注") String remark
    ) {
    }

    /** 示例订单列表与详情视图对象 */
    @Schema(description = "示例订单视图对象")
    public record SampleOrderVO(
            Long id,
            String orderNo,
            String customerName,
            String region,
            BigDecimal amount,
            String status,
            LocalDate orderDate,
            String remark,
            Long deptId,
            Long ownerId,
            LocalDateTime createdAt
    ) {
    }
}
