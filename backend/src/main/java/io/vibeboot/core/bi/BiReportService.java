package io.vibeboot.core.bi;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.bi.entity.BiReportEntity;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.model.ReportSpec;
import io.vibeboot.core.bi.repository.BiReportRepository;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 低代码 BI 独立报表管理与发布服务：
 * 维护报表草稿/已发布双态、字段校验、版本快照发布与回滚、菜单挂载及运行时安全查询。
 */
@Service
@RequiredArgsConstructor
public class BiReportService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{1,63}$");
    private static final Set<String> ALLOWED_TYPES = Set.of("DETAIL", "SUMMARY", "PIVOT");
    private static final String RESOURCE_TYPE = "REPORT";
    private static final String MENU_PREFIX = "bi_rpt_";

    private final BiReportRepository reportRepository;
    private final BiDatasetService datasetService;
    private final BiReportQueryService reportQueryService;
    private final BiPublishSupportService publishSupportService;
    private final ObjectMapper objectMapper;

    /**
     * 分页查询报表管理列表（默认每页 10 条，按更新时间与主键倒序）。
     *
     * @param page        页码（从 1 开始）
     * @param size        每页条数
     * @param keyword     编码或标题关键字
     * @param datasetCode 数据集编码筛选
     * @param reportType  报表类型筛选
     * @param status      发布状态筛选
     * @return 分页报表摘要
     */
    @Transactional(readOnly = true)
    public PageResult<ReportSummaryVO> page(
            int page,
            int size,
            String keyword,
            String datasetCode,
            String reportType,
            String status
    ) {
        Specification<BiReportEntity> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim().toLowerCase() + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("title")), like)
                ));
            }
            if (StringUtils.hasText(datasetCode)) {
                preds.add(cb.equal(root.get("datasetCode"), datasetCode.trim()));
            }
            if (StringUtils.hasText(reportType)) {
                preds.add(cb.equal(root.get("reportType"), reportType.trim().toUpperCase()));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status.trim().toUpperCase()));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Page<BiReportEntity> result = reportRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")))
        );
        return PageResult.from(result.map(this::toSummaryVO));
    }

    /**
     * 查询全量报表简要管理清单（兼容下拉与概览场景）。
     *
     * @return 报表摘要列表
     */
    @Transactional(readOnly = true)
    public List<ReportSummaryVO> listAllManage() {
        return reportRepository.findAllByOrderByMenuOrderAscIdAsc().stream()
                .map(this::toSummaryVO)
                .toList();
    }

    /**
     * 查询单个报表的完整草稿配置与当前已授权角色列表。
     *
     * @param id 报表主键 ID
     * @return 报表详情视图
     */
    @Transactional(readOnly = true)
    public ReportDetailVO getDetail(Long id) {
        BiReportEntity entity = findEntity(id);
        ReportSpec spec = parseSpec(entity.getDraftConfigJson());
        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + entity.getCode());
        return toDetailVO(entity, spec, roleIds);
    }

    /**
     * 新增报表草稿（初始版本 0，不影响在线菜单）。
     *
     * @param req 报表保存请求
     * @return 新增后的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO create(ReportSaveReq req) {
        String code = normalizeCode(req.code());
        if (reportRepository.existsByCode(code)) {
            throw new BizException(ErrorCode.CONFLICT, "报表编码已存在: " + code);
        }
        ReportSpec spec = buildValidatedSpec(code, req);
        BiReportEntity entity = new BiReportEntity();
        entity.setCode(code);
        entity.setStatus("DRAFT");
        entity.setCurrentVersion(0);
        applyDraftFields(entity, req, spec);
        return toDetailVO(reportRepository.save(entity), spec, List.of());
    }

    /**
     * 更新报表草稿（仅修改草稿配置，已发布线上快照保持稳定直至再次发布）。
     *
     * @param id  报表主键 ID
     * @param req 报表保存请求
     * @return 更新后的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO update(Long id, ReportSaveReq req) {
        BiReportEntity entity = findEntity(id);
        ReportSpec spec = buildValidatedSpec(entity.getCode(), req);
        applyDraftFields(entity, req, spec);
        BiReportEntity saved = reportRepository.save(entity);
        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, spec, roleIds);
    }

    /**
     * 复制现有报表为新草稿。
     *
     * @param id  源报表主键 ID
     * @param req 复制目标编码与标题
     * @return 新创建的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO cloneReport(Long id, CloneReportReq req) {
        BiReportEntity src = findEntity(id);
        String newCode = normalizeCode(req.newCode());
        if (reportRepository.existsByCode(newCode)) {
            throw new BizException(ErrorCode.CONFLICT, "目标报表编码已存在: " + newCode);
        }
        ReportSpec clonedSpec = parseSpec(src.getDraftConfigJson());
        clonedSpec.setCode(newCode);
        clonedSpec.setTitle(StringUtils.hasText(req.newTitle()) ? req.newTitle().trim() : src.getTitle() + "（副本）");

        BiReportEntity target = new BiReportEntity();
        target.setCode(newCode);
        target.setTitle(clonedSpec.getTitle());
        target.setDescription(src.getDescription());
        target.setDatasetCode(src.getDatasetCode());
        target.setReportType(src.getReportType());
        target.setPermission("bi:report:" + newCode);
        target.setStatus("DRAFT");
        target.setCurrentVersion(0);
        target.setMountMenu(src.getMountMenu());
        target.setMenuIcon(src.getMenuIcon());
        target.setMenuOrder(src.getMenuOrder());
        target.setDraftConfigJson(writeJson(clonedSpec));
        BiReportEntity saved = reportRepository.save(target);
        return toDetailVO(saved, clonedSpec, List.of());
    }

    /**
     * 逻辑删除报表（同时卸载已挂载菜单并在原编码追加归档后缀）。
     *
     * @param id 报表主键 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        BiReportEntity entity = findEntity(id);
        publishSupportService.unmountMenu(MENU_PREFIX + entity.getCode());
        entity.setCode(entity.getCode() + "_del_" + entity.getId());
        entity.setDeleted(true);
        reportRepository.save(entity);
    }

    /**
     * 发布报表：校验配置合法性、生成递增版本快照、更新已发布配置、同步「数据分析」菜单与角色授权。
     *
     * @param id       报表主键 ID
     * @param req      发布与授权参数
     * @param operator 当前操作人
     * @return 发布后的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO publish(Long id, PublishReportReq req, CurrentUser operator) {
        BiReportEntity entity = findEntity(id);
        ReportSpec spec = parseSpec(entity.getDraftConfigJson());
        validateSpecAgainstDataset(spec);

        int nextVer = (entity.getCurrentVersion() != null ? entity.getCurrentVersion() : 0) + 1;
        boolean mountMenu = req.mountMenu() != null ? req.mountMenu() : Boolean.TRUE.equals(entity.getMountMenu());
        String menuIcon = StringUtils.hasText(req.menuIcon()) ? req.menuIcon().trim() : entity.getMenuIcon();
        int menuOrder = req.menuOrder() != null ? req.menuOrder() : (entity.getMenuOrder() != null ? entity.getMenuOrder() : 20);
        String perm = StringUtils.hasText(req.permission()) ? req.permission().trim() : entity.getPermission();

        entity.setMountMenu(mountMenu);
        entity.setMenuIcon(menuIcon);
        entity.setMenuOrder(menuOrder);
        entity.setPermission(perm);
        entity.setStatus("PUBLISHED");
        entity.setCurrentVersion(nextVer);
        entity.setPublishedConfigJson(entity.getDraftConfigJson());
        entity.setPublishedAt(LocalDateTime.now());
        entity.setPublishedBy(operator != null ? operator.userId() : null);
        BiReportEntity saved = reportRepository.save(entity);

        String remark = StringUtils.hasText(req.remark()) ? req.remark().trim() : "发布版本 v" + nextVer;
        publishSupportService.recordVersion(
                RESOURCE_TYPE, saved.getId(), saved.getCode(), nextVer,
                saved.getTitle(), saved.getPublishedConfigJson(), remark, operator
        );

        publishSupportService.syncPublishedMenu(
                MENU_PREFIX + saved.getCode(),
                saved.getTitle(),
                "/bi/report/" + saved.getCode(),
                "core/bi/BiReportPage",
                saved.getMenuIcon(),
                saved.getPermission(),
                saved.getMenuOrder(),
                Boolean.TRUE.equals(saved.getMountMenu()),
                req.authorizedRoleIds()
        );

        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, spec, roleIds);
    }

    /**
     * 下线报表（状态置为 OFFLINE 并从「数据分析」目录卸载菜单）。
     *
     * @param id 报表主键 ID
     * @return 更新后的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO offline(Long id) {
        BiReportEntity entity = findEntity(id);
        entity.setStatus("OFFLINE");
        BiReportEntity saved = reportRepository.save(entity);
        publishSupportService.unmountMenu(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, parseSpec(saved.getDraftConfigJson()), List.of());
    }

    /**
     * 查询指定报表的全部发布历史版本快照。
     *
     * @param id 报表主键 ID
     * @return 版本快照列表
     */
    @Transactional(readOnly = true)
    public List<BiPublishSupportService.PublishVersionVO> listVersions(Long id) {
        findEntity(id);
        return publishSupportService.listVersions(RESOURCE_TYPE, id);
    }

    /**
     * 一键回滚至指定历史版本（生成新的递增版本号快照，同时同步草稿与已发布态）。
     *
     * @param id        报表主键 ID
     * @param versionNo 目标历史版本号
     * @param operator  当前操作人
     * @return 回滚后的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO rollback(Long id, int versionNo, CurrentUser operator) {
        BiReportEntity entity = findEntity(id);
        BiPublishSupportService.PublishVersionVO targetVer = publishSupportService.findVersion(RESOURCE_TYPE, id, versionNo);
        ReportSpec restoredSpec = parseSpec(targetVer.configJson());
        restoredSpec.setCode(entity.getCode());
        validateSpecAgainstDataset(restoredSpec);

        int nextVer = (entity.getCurrentVersion() != null ? entity.getCurrentVersion() : 0) + 1;
        entity.setTitle(restoredSpec.getTitle());
        entity.setDescription(restoredSpec.getDescription());
        entity.setDatasetCode(restoredSpec.getDatasetCode());
        entity.setReportType(restoredSpec.getReportType());
        entity.setDraftConfigJson(targetVer.configJson());
        entity.setPublishedConfigJson(targetVer.configJson());
        entity.setStatus("PUBLISHED");
        entity.setCurrentVersion(nextVer);
        entity.setPublishedAt(LocalDateTime.now());
        entity.setPublishedBy(operator != null ? operator.userId() : null);
        BiReportEntity saved = reportRepository.save(entity);

        publishSupportService.recordVersion(
                RESOURCE_TYPE, saved.getId(), saved.getCode(), nextVer,
                saved.getTitle(), saved.getPublishedConfigJson(),
                "从 v" + versionNo + " 回滚恢复", operator
        );

        publishSupportService.syncPublishedMenu(
                MENU_PREFIX + saved.getCode(),
                saved.getTitle(),
                "/bi/report/" + saved.getCode(),
                "core/bi/BiReportPage",
                saved.getMenuIcon(),
                saved.getPermission(),
                saved.getMenuOrder() != null ? saved.getMenuOrder() : 20,
                Boolean.TRUE.equals(saved.getMountMenu()),
                null
        );

        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, restoredSpec, roleIds);
    }

    /**
     * 导出报表草稿配置 JSON 文本。
     *
     * @param id 报表主键 ID
     * @return JSON 字符串
     */
    @Transactional(readOnly = true)
    public String exportConfigJson(Long id) {
        BiReportEntity entity = findEntity(id);
        ReportSpec spec = parseSpec(entity.getDraftConfigJson());
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(spec);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "导出报表 JSON 失败", e.getMessage());
        }
    }

    /**
     * 通过 JSON 配置导入生成新报表草稿。
     *
     * @param req 导入请求
     * @return 创建后的报表详情
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportDetailVO importConfigJson(ImportReportJsonReq req) {
        ReportSpec spec;
        try {
            spec = objectMapper.readValue(req.configJson(), ReportSpec.class);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报表 JSON 解析失败: " + e.getMessage());
        }
        String targetCode = normalizeCode(StringUtils.hasText(req.code()) ? req.code() : spec.getCode());
        String targetTitle = StringUtils.hasText(req.title()) ? req.title().trim() : spec.getTitle();
        if (!StringUtils.hasText(targetTitle)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "导入配置缺少报表标题");
        }
        spec.setCode(targetCode);
        spec.setTitle(targetTitle);

        ReportSaveReq saveReq = new ReportSaveReq(
                targetCode,
                targetTitle,
                spec.getDescription(),
                spec.getDatasetCode(),
                spec.getReportType(),
                "bi:report:" + targetCode,
                true,
                "Document",
                20,
                spec.getColumns(),
                spec.getPivotConfig(),
                spec.getFilters(),
                spec.getDefaultSort(),
                spec.isSummaryEnabled(),
                spec.getPageSize()
        );
        return create(saveReq);
    }

    /**
     * 设计器内试跑未保存草稿报表配置。
     *
     * @param req  试跑请求（包含草稿配置与分页筛选参数）
     * @param user 当前用户
     * @return 试跑结果
     */
    @Transactional(readOnly = true)
    public BiReportQueryService.ReportQueryResult previewDraft(ReportPreviewReq req, CurrentUser user) {
        if (req == null || req.report() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "预览请求缺少报表配置");
        }
        String code = StringUtils.hasText(req.report().code()) ? req.report().code().trim() : "preview_report";
        ReportSpec spec = buildValidatedSpec(code, req.report());
        DatasetSpec dataset = datasetService.getSpecByCode(spec.getDatasetCode());
        BiReportQueryService.ReportQueryReq queryReq = new BiReportQueryService.ReportQueryReq(
                req.page(), req.size(), req.filters(), req.sortField(), req.sortDir()
        );
        return reportQueryService.executeReport(spec, dataset, queryReq, user, false);
    }

    /**
     * 运行时获取已发布报表的完整元数据（校验访问权限）。
     *
     * @param code 报表编码
     * @return 已发布报表运行时元数据
     */
    @Transactional(readOnly = true)
    public ReportSpec getPublishedSpecWithPermCheck(String code) {
        BiReportEntity entity = reportRepository.findByCode(code)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "报表不存在: " + code));
        if (!"PUBLISHED".equalsIgnoreCase(entity.getStatus()) || entity.getPublishedConfigJson() == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报表尚未发布或已下线: " + code);
        }
        StpUtil.checkPermission(entity.getPermission());
        ReportSpec spec = parseSpec(entity.getPublishedConfigJson());
        spec.setCode(entity.getCode());
        spec.setTitle(entity.getTitle());
        return spec;
    }

    /**
     * 运行时查询已发布报表数据（同时校验报表权限与底层数据集权限）。
     *
     * @param code      报表编码
     * @param queryReq  分页、筛选与排序参数
     * @param user      当前用户上下文
     * @param forExport 是否用于文件导出
     * @return 报表查询结果（含标题供导出命名）
     */
    @Transactional(readOnly = true)
    public RuntimeQueryBundle queryRuntime(
            String code,
            BiReportQueryService.ReportQueryReq queryReq,
            CurrentUser user,
            boolean forExport
    ) {
        ReportSpec spec = getPublishedSpecWithPermCheck(code);
        DatasetSpec dataset = datasetService.getSpecByCode(spec.getDatasetCode());
        StpUtil.checkPermission(dataset.getPermission());
        BiReportQueryService.ReportQueryResult result = reportQueryService.executeReport(spec, dataset, queryReq, user, forExport);
        return new RuntimeQueryBundle(spec.getTitle(), result);
    }

    private BiReportEntity findEntity(Long id) {
        return reportRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "报表不存在"));
    }

    private ReportSpec buildValidatedSpec(String code, ReportSaveReq req) {
        if (!StringUtils.hasText(req.title())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报表标题不能为空");
        }
        if (!StringUtils.hasText(req.datasetCode())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择关联数据集");
        }
        String reportType = StringUtils.hasText(req.reportType()) ? req.reportType().trim().toUpperCase() : "SUMMARY";
        if (!ALLOWED_TYPES.contains(reportType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的报表类型: " + reportType);
        }

        ReportSpec spec = new ReportSpec();
        spec.setCode(code);
        spec.setTitle(req.title().trim());
        spec.setDescription(req.description() != null ? req.description().trim() : null);
        spec.setDatasetCode(req.datasetCode().trim());
        spec.setReportType(reportType);
        spec.setColumns(req.columns() != null ? req.columns() : List.of());
        spec.setPivotConfig(req.pivotConfig() != null ? req.pivotConfig() : new ReportSpec.PivotConfig());
        spec.setFilters(req.filters() != null ? req.filters() : List.of());
        spec.setDefaultSort(req.defaultSort() != null ? req.defaultSort() : new ReportSpec.SortConfig());
        spec.setSummaryEnabled(req.summaryEnabled() == null || req.summaryEnabled());
        int pageSize = req.pageSize() != null && req.pageSize() > 0
                ? Math.min(req.pageSize(), PageConstants.MAX_PAGE_SIZE)
                : PageConstants.DEFAULT_PAGE_SIZE;
        spec.setPageSize(pageSize);

        validateSpecAgainstDataset(spec);
        return spec;
    }

    private void validateSpecAgainstDataset(ReportSpec spec) {
        DatasetSpec dataset = datasetService.getSpecByCode(spec.getDatasetCode());
        Set<String> dimFields = new HashSet<>();
        dataset.getDimensions().forEach(d -> dimFields.add(d.getField()));
        Set<String> metricFields = new HashSet<>();
        dataset.getMetrics().forEach(m -> metricFields.add(m.getField()));

        if ("PIVOT".equals(spec.getReportType())) {
            ReportSpec.PivotConfig p = spec.getPivotConfig();
            if (p == null || p.getRowDimensions().isEmpty()
                    || !StringUtils.hasText(p.getColumnDimension())
                    || p.getMetrics().isEmpty()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "交叉透视表必须配置行维度、列维度与聚合指标");
            }
            for (String rd : p.getRowDimensions()) {
                if (!dimFields.contains(rd)) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "透视行维度不存在于数据集: " + rd);
                }
            }
            if (!dimFields.contains(p.getColumnDimension())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "透视列维度不存在于数据集: " + p.getColumnDimension());
            }
            for (String m : p.getMetrics()) {
                if (!metricFields.contains(m)) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "透视指标不存在于数据集: " + m);
                }
            }
            return;
        }

        if (spec.getColumns() == null || spec.getColumns().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少配置一列报表展示字段");
        }
        for (ReportSpec.ReportColumnDef col : spec.getColumns()) {
            String field = BiSqlGuard.requireIdentifier(col.getField());
            if ("SUMMARY".equals(spec.getReportType()) && !dimFields.contains(field) && !metricFields.contains(field)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "汇总报表列 [" + field + "] 在数据集中未定义");
            }
        }
    }

    private void applyDraftFields(BiReportEntity entity, ReportSaveReq req, ReportSpec spec) {
        entity.setTitle(spec.getTitle());
        entity.setDescription(spec.getDescription());
        entity.setDatasetCode(spec.getDatasetCode());
        entity.setReportType(spec.getReportType());
        entity.setPermission(StringUtils.hasText(req.permission()) ? req.permission().trim() : "bi:report:" + entity.getCode());
        entity.setMountMenu(req.mountMenu() == null || req.mountMenu());
        entity.setMenuIcon(StringUtils.hasText(req.menuIcon()) ? req.menuIcon().trim() : "Document");
        entity.setMenuOrder(req.menuOrder() != null ? req.menuOrder() : 20);
        entity.setDraftConfigJson(writeJson(spec));
    }

    private String normalizeCode(String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报表编码不能为空");
        }
        String code = rawCode.trim().toLowerCase();
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报表编码仅允许小写字母、数字和下划线，且以字母开头（2~64位）");
        }
        return code;
    }

    private ReportSpec parseSpec(String json) {
        try {
            return objectMapper.readValue(json, ReportSpec.class);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "解析报表配置失败", e.getMessage());
        }
    }

    private String writeJson(ReportSpec spec) {
        try {
            return objectMapper.writeValueAsString(spec);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "序列化报表配置失败", e.getMessage());
        }
    }

    private ReportSummaryVO toSummaryVO(BiReportEntity r) {
        return new ReportSummaryVO(
                r.getId(),
                r.getCode(),
                r.getTitle(),
                r.getDescription(),
                r.getDatasetCode(),
                r.getReportType(),
                r.getPermission(),
                r.getStatus(),
                r.getCurrentVersion(),
                Boolean.TRUE.equals(r.getMountMenu()),
                r.getPublishedAt(),
                r.getUpdatedAt()
        );
    }

    private ReportDetailVO toDetailVO(BiReportEntity r, ReportSpec spec, List<Long> authorizedRoleIds) {
        return new ReportDetailVO(
                r.getId(),
                r.getCode(),
                r.getTitle(),
                r.getDescription(),
                r.getDatasetCode(),
                r.getReportType(),
                r.getPermission(),
                r.getStatus(),
                r.getCurrentVersion(),
                Boolean.TRUE.equals(r.getMountMenu()),
                r.getMenuIcon(),
                r.getMenuOrder(),
                spec.getColumns(),
                spec.getPivotConfig(),
                spec.getFilters(),
                spec.getDefaultSort(),
                spec.isSummaryEnabled(),
                spec.getPageSize(),
                authorizedRoleIds,
                r.getPublishedAt(),
                r.getUpdatedAt()
        );
    }

    /** 报表分页摘要视图对象 */
    public record ReportSummaryVO(
            Long id,
            String code,
            String title,
            String description,
            String datasetCode,
            String reportType,
            String permission,
            String status,
            Integer currentVersion,
            boolean mountMenu,
            LocalDateTime publishedAt,
            LocalDateTime updatedAt
    ) {
    }

    /** 报表完整详情视图对象 */
    public record ReportDetailVO(
            Long id,
            String code,
            String title,
            String description,
            String datasetCode,
            String reportType,
            String permission,
            String status,
            Integer currentVersion,
            boolean mountMenu,
            String menuIcon,
            Integer menuOrder,
            List<ReportSpec.ReportColumnDef> columns,
            ReportSpec.PivotConfig pivotConfig,
            List<DashboardSpec.GlobalFilterDef> filters,
            ReportSpec.SortConfig defaultSort,
            boolean summaryEnabled,
            int pageSize,
            List<Long> authorizedRoleIds,
            LocalDateTime publishedAt,
            LocalDateTime updatedAt
    ) {
    }

    /** 报表新增/修改请求 */
    public record ReportSaveReq(
            String code,
            @NotBlank(message = "报表标题不能为空") String title,
            String description,
            @NotBlank(message = "数据集编码不能为空") String datasetCode,
            @NotBlank(message = "报表类型不能为空") String reportType,
            String permission,
            Boolean mountMenu,
            String menuIcon,
            Integer menuOrder,
            List<ReportSpec.ReportColumnDef> columns,
            ReportSpec.PivotConfig pivotConfig,
            List<DashboardSpec.GlobalFilterDef> filters,
            ReportSpec.SortConfig defaultSort,
            Boolean summaryEnabled,
            Integer pageSize
    ) {
    }

    /** 发布报表与角色授权请求 */
    public record PublishReportReq(
            String remark,
            Boolean mountMenu,
            String menuIcon,
            Integer menuOrder,
            String permission,
            List<Long> authorizedRoleIds
    ) {
    }

    /** 复制报表请求 */
    public record CloneReportReq(
            @NotBlank(message = "新报表编码不能为空") String newCode,
            String newTitle
    ) {
    }

    /** 导入报表 JSON 请求 */
    public record ImportReportJsonReq(
            @NotBlank(message = "JSON 配置内容不能为空") String configJson,
            String code,
            String title
    ) {
    }

    /** 设计器在线试跑请求 */
    public record ReportPreviewReq(
            ReportSaveReq report,
            int page,
            int size,
            Map<String, Object> filters,
            String sortField,
            String sortDir
    ) {
    }

    /** 运行时查询及导出标题包装 */
    public record RuntimeQueryBundle(String title, BiReportQueryService.ReportQueryResult result) {
    }
}
