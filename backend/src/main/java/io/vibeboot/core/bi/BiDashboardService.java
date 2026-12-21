package io.vibeboot.core.bi;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.bi.entity.BiDashboardEntity;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.repository.BiDashboardRepository;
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
 * 低代码 BI 看板管理与发布服务：
 * 维护看板草稿/已发布双态、10 类组件引用校验（含多 Tab 递归校验）、版本快照发布与回滚、
 * 「数据分析」菜单挂载与角色批量授权、复制、JSON 导入导出及单组件实时试跑。
 */
@Service
@RequiredArgsConstructor
public class BiDashboardService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{1,63}$");
    private static final Set<String> ALLOWED_WIDGET_TYPES = Set.of(
            "kpi", "bar", "line", "pie", "funnel", "gauge", "table", "report", "text", "tabs"
    );
    private static final Set<String> ALLOWED_THEMES = Set.of("LIGHT", "DARK");
    private static final String RESOURCE_TYPE = "DASHBOARD";
    private static final String MENU_PREFIX = "bi_dash_";

    private final BiDashboardRepository dashboardRepository;
    private final BiReportRepository reportRepository;
    private final BiDatasetService datasetService;
    private final SafeQueryEngine safeQueryEngine;
    private final BiPublishSupportService publishSupportService;
    private final ObjectMapper objectMapper;

    /**
     * 分页查询看板管理列表（默认每页 10 条，按更新时间与主键倒序）。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @param keyword 编码或标题关键字
     * @param theme   主题模式筛选（LIGHT / DARK）
     * @param status  发布状态筛选
     * @return 分页看板摘要
     */
    @Transactional(readOnly = true)
    public PageResult<DashboardSummaryVO> page(
            int page,
            int size,
            String keyword,
            String theme,
            String status
    ) {
        Specification<BiDashboardEntity> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim().toLowerCase() + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("title")), like)
                ));
            }
            if (StringUtils.hasText(theme)) {
                preds.add(cb.equal(root.get("theme"), theme.trim().toUpperCase()));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status.trim().toUpperCase()));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Page<BiDashboardEntity> result = dashboardRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")))
        );
        return PageResult.from(result.map(this::toSummaryVO));
    }

    /**
     * 查询单个看板的完整草稿配置与当前已授权角色列表。
     *
     * @param id 看板主键 ID
     * @return 看板详情视图
     */
    @Transactional(readOnly = true)
    public DashboardDetailManageVO getDetail(Long id) {
        BiDashboardEntity entity = findEntity(id);
        DashboardSpec spec = parseSpec(entity.getDraftConfigJson());
        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + entity.getCode());
        return toDetailVO(entity, spec, roleIds);
    }

    /**
     * 新增看板草稿（初始版本号 0，不影响线上已发布菜单）。
     *
     * @param req 看板保存请求
     * @return 新增后的看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO create(DashboardSaveReq req) {
        String code = normalizeCode(req.code());
        if (dashboardRepository.existsByCode(code)) {
            throw new BizException(ErrorCode.CONFLICT, "看板编码已存在: " + code);
        }
        DashboardSpec spec = buildValidatedSpec(code, req);
        BiDashboardEntity entity = new BiDashboardEntity();
        entity.setCode(code);
        entity.setStatus("DRAFT");
        entity.setCurrentVersion(0);
        applyDraftFields(entity, req, spec);
        return toDetailVO(dashboardRepository.save(entity), spec, List.of());
    }

    /**
     * 更新看板草稿（不覆盖线上已发布快照）。
     *
     * @param id  看板主键 ID
     * @param req 看板保存请求
     * @return 更新后的看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO update(Long id, DashboardSaveReq req) {
        BiDashboardEntity entity = findEntity(id);
        DashboardSpec spec = buildValidatedSpec(entity.getCode(), req);
        applyDraftFields(entity, req, spec);
        BiDashboardEntity saved = dashboardRepository.save(entity);
        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, spec, roleIds);
    }

    /**
     * 复制现有看板为新草稿。
     *
     * @param id  源看板主键 ID
     * @param req 复制参数
     * @return 新看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO cloneDashboard(Long id, CloneDashboardReq req) {
        BiDashboardEntity src = findEntity(id);
        String newCode = normalizeCode(req.newCode());
        if (dashboardRepository.existsByCode(newCode)) {
            throw new BizException(ErrorCode.CONFLICT, "目标看板编码已存在: " + newCode);
        }
        DashboardSpec clonedSpec = parseSpec(src.getDraftConfigJson());
        clonedSpec.setCode(newCode);
        clonedSpec.setTitle(StringUtils.hasText(req.newTitle()) ? req.newTitle().trim() : src.getTitle() + "（副本）");

        BiDashboardEntity target = new BiDashboardEntity();
        target.setCode(newCode);
        target.setTitle(clonedSpec.getTitle());
        target.setDescription(src.getDescription());
        target.setPermission("bi:dashboard:" + newCode);
        target.setTheme(src.getTheme());
        target.setStatus("DRAFT");
        target.setCurrentVersion(0);
        target.setMountMenu(src.getMountMenu());
        target.setMenuIcon(src.getMenuIcon());
        target.setMenuOrder(src.getMenuOrder());
        target.setDraftConfigJson(writeJson(clonedSpec));
        BiDashboardEntity saved = dashboardRepository.save(target);
        return toDetailVO(saved, clonedSpec, List.of());
    }

    /**
     * 逻辑删除看板（卸载已挂载菜单并追加归档后缀以便编码复用）。
     *
     * @param id 看板主键 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        BiDashboardEntity entity = findEntity(id);
        publishSupportService.unmountMenu(MENU_PREFIX + entity.getCode());
        entity.setCode(entity.getCode() + "_del_" + entity.getId());
        entity.setDeleted(true);
        dashboardRepository.save(entity);
    }

    /**
     * 发布看板草稿并生成版本快照、挂载「数据分析」菜单与批量角色授权。
     *
     * @param id       看板主键 ID
     * @param req      发布与授权参数
     * @param operator 当前操作人
     * @return 发布后的看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO publish(Long id, PublishDashboardReq req, CurrentUser operator) {
        BiDashboardEntity entity = findEntity(id);
        DashboardSpec spec = parseSpec(entity.getDraftConfigJson());
        validateWidgetsRecursive(spec.getWidgets(), new HashSet<>());

        int nextVer = (entity.getCurrentVersion() != null ? entity.getCurrentVersion() : 0) + 1;
        boolean mountMenu = req.mountMenu() != null ? req.mountMenu() : Boolean.TRUE.equals(entity.getMountMenu());
        String menuIcon = StringUtils.hasText(req.menuIcon()) ? req.menuIcon().trim() : entity.getMenuIcon();
        int menuOrder = req.menuOrder() != null ? req.menuOrder() : (entity.getMenuOrder() != null ? entity.getMenuOrder() : 10);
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
        BiDashboardEntity saved = dashboardRepository.save(entity);

        String remark = StringUtils.hasText(req.remark()) ? req.remark().trim() : "发布版本 v" + nextVer;
        publishSupportService.recordVersion(
                RESOURCE_TYPE, saved.getId(), saved.getCode(), nextVer,
                saved.getTitle(), saved.getPublishedConfigJson(), remark, operator
        );

        publishSupportService.syncPublishedMenu(
                MENU_PREFIX + saved.getCode(),
                saved.getTitle(),
                "/bi/view/" + saved.getCode(),
                "core/bi/BiDashboardPage",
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
     * 下线已发布看板并卸载对应菜单。
     *
     * @param id 看板主键 ID
     * @return 更新后的看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO offline(Long id) {
        BiDashboardEntity entity = findEntity(id);
        entity.setStatus("OFFLINE");
        BiDashboardEntity saved = dashboardRepository.save(entity);
        publishSupportService.unmountMenu(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, parseSpec(saved.getDraftConfigJson()), List.of());
    }

    /**
     * 查询看板发布版本快照历史。
     *
     * @param id 看板主键 ID
     * @return 版本快照列表
     */
    @Transactional(readOnly = true)
    public List<BiPublishSupportService.PublishVersionVO> listVersions(Long id) {
        findEntity(id);
        return publishSupportService.listVersions(RESOURCE_TYPE, id);
    }

    /**
     * 回滚看板至指定历史版本快照（生成递增新版本号以保留完整审计链）。
     *
     * @param id        看板主键 ID
     * @param versionNo 目标历史版本号
     * @param operator  当前操作人
     * @return 回滚后的看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO rollback(Long id, int versionNo, CurrentUser operator) {
        BiDashboardEntity entity = findEntity(id);
        BiPublishSupportService.PublishVersionVO targetVer = publishSupportService.findVersion(RESOURCE_TYPE, id, versionNo);
        DashboardSpec restoredSpec = parseSpec(targetVer.configJson());
        restoredSpec.setCode(entity.getCode());
        validateWidgetsRecursive(restoredSpec.getWidgets(), new HashSet<>());

        int nextVer = (entity.getCurrentVersion() != null ? entity.getCurrentVersion() : 0) + 1;
        entity.setTitle(restoredSpec.getTitle());
        entity.setDescription(restoredSpec.getDescription());
        entity.setTheme(normalizeTheme(restoredSpec.getTheme()));
        entity.setDraftConfigJson(targetVer.configJson());
        entity.setPublishedConfigJson(targetVer.configJson());
        entity.setStatus("PUBLISHED");
        entity.setCurrentVersion(nextVer);
        entity.setPublishedAt(LocalDateTime.now());
        entity.setPublishedBy(operator != null ? operator.userId() : null);
        BiDashboardEntity saved = dashboardRepository.save(entity);

        publishSupportService.recordVersion(
                RESOURCE_TYPE, saved.getId(), saved.getCode(), nextVer,
                saved.getTitle(), saved.getPublishedConfigJson(),
                "从 v" + versionNo + " 回滚恢复", operator
        );

        publishSupportService.syncPublishedMenu(
                MENU_PREFIX + saved.getCode(),
                saved.getTitle(),
                "/bi/view/" + saved.getCode(),
                "core/bi/BiDashboardPage",
                saved.getMenuIcon(),
                saved.getPermission(),
                saved.getMenuOrder() != null ? saved.getMenuOrder() : 10,
                Boolean.TRUE.equals(saved.getMountMenu()),
                null
        );

        List<Long> roleIds = publishSupportService.getAuthorizedRoleIds(MENU_PREFIX + saved.getCode());
        return toDetailVO(saved, restoredSpec, roleIds);
    }

    /**
     * 导出看板草稿配置 JSON 文本。
     *
     * @param id 看板主键 ID
     * @return 美化后的 JSON 字符串
     */
    @Transactional(readOnly = true)
    public String exportConfigJson(Long id) {
        BiDashboardEntity entity = findEntity(id);
        DashboardSpec spec = parseSpec(entity.getDraftConfigJson());
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(spec);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "导出看板 JSON 失败", e.getMessage());
        }
    }

    /**
     * 通过 JSON 配置导入创建新看板草稿。
     *
     * @param req 导入请求
     * @return 创建后的看板详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DashboardDetailManageVO importConfigJson(ImportDashboardJsonReq req) {
        DashboardSpec spec;
        try {
            spec = objectMapper.readValue(req.configJson(), DashboardSpec.class);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "看板 JSON 解析失败: " + e.getMessage());
        }
        String targetCode = normalizeCode(StringUtils.hasText(req.code()) ? req.code() : spec.getCode());
        String targetTitle = StringUtils.hasText(req.title()) ? req.title().trim() : spec.getTitle();
        if (!StringUtils.hasText(targetTitle)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "导入配置缺少看板标题");
        }
        spec.setCode(targetCode);
        spec.setTitle(targetTitle);

        DashboardSaveReq saveReq = new DashboardSaveReq(
                targetCode,
                targetTitle,
                spec.getDescription(),
                "bi:dashboard:" + targetCode,
                normalizeTheme(spec.getTheme()),
                spec.getRefreshIntervalSeconds() != null ? spec.getRefreshIntervalSeconds() : 0,
                true,
                "DataAnalysis",
                10,
                spec.getGlobalFilters(),
                spec.getWidgets()
        );
        return create(saveReq);
    }

    /**
     * 设计器画布单组件实时预览（自动按当前用户上下文注入行级数据权限）。
     *
     * @param req  预览请求
     * @param user 当前登录用户
     * @return 组件渲染结果
     */
    @Transactional(readOnly = true)
    public Object previewWidget(PreviewWidgetReq req, CurrentUser user) {
        if (req == null || req.widget() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "预览请求缺少组件配置");
        }
        DashboardSpec.WidgetSpec w = req.widget();
        if ("text".equalsIgnoreCase(w.getType()) || "tabs".equalsIgnoreCase(w.getType()) || "report".equalsIgnoreCase(w.getType())) {
            return Map.of();
        }
        validateSingleWidget(w);
        DatasetSpec ds = datasetService.getSpecByCode(w.getDataset());
        return safeQueryEngine.executeWidgetForDataset(ds, w, req.filters() != null ? req.filters() : Map.of(), user);
    }

    /**
     * 查询所有已发布报表选项（供看板设计器配置「嵌入式报表」与「图表下钻目标」）。
     *
     * @return 已发布报表下拉选项列表
     */
    @Transactional(readOnly = true)
    public List<PublishedReportOptionVO> listPublishedReports() {
        return reportRepository.findAllByStatusOrderByMenuOrderAscIdAsc("PUBLISHED").stream()
                .map(r -> new PublishedReportOptionVO(r.getCode(), r.getTitle(), r.getDatasetCode(), r.getReportType()))
                .toList();
    }

    private BiDashboardEntity findEntity(Long id) {
        return dashboardRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "看板不存在"));
    }

    private DashboardSpec buildValidatedSpec(String code, DashboardSaveReq req) {
        if (!StringUtils.hasText(req.title())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "看板标题不能为空");
        }
        DashboardSpec spec = new DashboardSpec();
        spec.setCode(code);
        spec.setTitle(req.title().trim());
        spec.setDescription(req.description() != null ? req.description().trim() : null);
        spec.setPermission(StringUtils.hasText(req.permission()) ? req.permission().trim() : "bi:dashboard:" + code);
        spec.setTheme(normalizeTheme(req.theme()));
        spec.setRefreshIntervalSeconds(req.refreshIntervalSeconds() != null && req.refreshIntervalSeconds() > 0
                ? req.refreshIntervalSeconds() : 0);
        spec.setGlobalFilters(req.globalFilters() != null ? req.globalFilters() : List.of());
        spec.setWidgets(req.widgets() != null ? req.widgets() : List.of());

        validateWidgetsRecursive(spec.getWidgets(), new HashSet<>());
        return spec;
    }

    private void validateWidgetsRecursive(List<DashboardSpec.WidgetSpec> widgets, Set<String> seenIds) {
        if (widgets == null) {
            return;
        }
        for (DashboardSpec.WidgetSpec w : widgets) {
            if (!StringUtils.hasText(w.getId())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "看板组件缺少唯一 ID");
            }
            if (!seenIds.add(w.getId())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "看板存在重复组件 ID: " + w.getId());
            }
            String type = w.getType() != null ? w.getType().trim().toLowerCase() : "";
            if (!ALLOWED_WIDGET_TYPES.contains(type)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "不支持的看板组件类型: " + w.getType());
            }
            w.setType(type);
            if ("tabs".equals(type)) {
                if (w.getTabs() != null) {
                    for (DashboardSpec.TabPaneSpec pane : w.getTabs()) {
                        validateWidgetsRecursive(pane.getWidgets(), seenIds);
                    }
                }
                continue;
            }
            if ("text".equals(type)) {
                continue;
            }
            if ("report".equals(type)) {
                if (StringUtils.hasText(w.getReportCode())) {
                    reportRepository.findByCode(w.getReportCode().trim())
                            .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST,
                                    "组件 [" + w.getId() + "] 引用的报表不存在: " + w.getReportCode()));
                }
                continue;
            }
            validateSingleWidget(w);
        }
    }

    private void validateSingleWidget(DashboardSpec.WidgetSpec w) {
        if (!StringUtils.hasText(w.getDataset())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 缺少数据集绑定");
        }
        DatasetSpec ds = datasetService.getSpecByCode(w.getDataset().trim());
        Set<String> dimFields = new HashSet<>();
        ds.getDimensions().forEach(d -> dimFields.add(d.getField()));
        Set<String> metricFields = new HashSet<>();
        ds.getMetrics().forEach(m -> metricFields.add(m.getField()));

        switch (w.getType()) {
            case "kpi", "gauge" -> {
                if (!StringUtils.hasText(w.getMetric()) || !metricFields.contains(w.getMetric())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 指标不存在: " + w.getMetric());
                }
                if (StringUtils.hasText(w.getSubMetric()) && !metricFields.contains(w.getSubMetric())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 副指标不存在: " + w.getSubMetric());
                }
            }
            case "pie", "funnel" -> {
                if (!StringUtils.hasText(w.getDimension()) || !dimFields.contains(w.getDimension())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 维度不存在: " + w.getDimension());
                }
                if (!StringUtils.hasText(w.getMetric()) || !metricFields.contains(w.getMetric())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 指标不存在: " + w.getMetric());
                }
            }
            case "bar", "line" -> {
                if (!StringUtils.hasText(w.getXAxis()) || !dimFields.contains(w.getXAxis())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] X 轴维度不存在: " + w.getXAxis());
                }
                if (w.getSeries() == null || w.getSeries().isEmpty()) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 缺少序列指标");
                }
                for (String s : w.getSeries()) {
                    if (!metricFields.contains(s)) {
                        throw new BizException(ErrorCode.BAD_REQUEST, "组件 [" + w.getId() + "] 序列指标不存在: " + s);
                    }
                }
            }
            case "table" -> {
                if (w.getColumns() == null || w.getColumns().isEmpty()) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "表格组件 [" + w.getId() + "] 缺少列配置");
                }
                for (String c : w.getColumns()) {
                    if (!dimFields.contains(c) && !metricFields.contains(c)) {
                        throw new BizException(ErrorCode.BAD_REQUEST, "表格组件 [" + w.getId() + "] 列不存在: " + c);
                    }
                }
            }
            default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的数据组件类型: " + w.getType());
        }
    }

    private void applyDraftFields(BiDashboardEntity entity, DashboardSaveReq req, DashboardSpec spec) {
        entity.setTitle(spec.getTitle());
        entity.setDescription(spec.getDescription());
        entity.setPermission(spec.getPermission());
        entity.setTheme(spec.getTheme());
        entity.setMountMenu(req.mountMenu() == null || req.mountMenu());
        entity.setMenuIcon(StringUtils.hasText(req.menuIcon()) ? req.menuIcon().trim() : "DataAnalysis");
        entity.setMenuOrder(req.menuOrder() != null ? req.menuOrder() : 10);
        entity.setDraftConfigJson(writeJson(spec));
    }

    private String normalizeCode(String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "看板编码不能为空");
        }
        String code = rawCode.trim().toLowerCase();
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "看板编码仅允许小写字母、数字和下划线，且以字母开头（2~64位）");
        }
        return code;
    }

    private String normalizeTheme(String rawTheme) {
        if (!StringUtils.hasText(rawTheme)) {
            return "LIGHT";
        }
        String upper = rawTheme.trim().toUpperCase();
        return ALLOWED_THEMES.contains(upper) ? upper : "LIGHT";
    }

    private DashboardSpec parseSpec(String json) {
        try {
            return objectMapper.readValue(json, DashboardSpec.class);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "解析看板配置失败", e.getMessage());
        }
    }

    private String writeJson(DashboardSpec spec) {
        try {
            return objectMapper.writeValueAsString(spec);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "序列化看板配置失败", e.getMessage());
        }
    }

    private DashboardSummaryVO toSummaryVO(BiDashboardEntity d) {
        return new DashboardSummaryVO(
                d.getId(),
                d.getCode(),
                d.getTitle(),
                d.getDescription(),
                d.getPermission(),
                d.getTheme(),
                d.getStatus(),
                d.getCurrentVersion(),
                Boolean.TRUE.equals(d.getMountMenu()),
                d.getPublishedAt(),
                d.getUpdatedAt()
        );
    }

    private DashboardDetailManageVO toDetailVO(BiDashboardEntity d, DashboardSpec spec, List<Long> authorizedRoleIds) {
        return new DashboardDetailManageVO(
                d.getId(),
                d.getCode(),
                d.getTitle(),
                d.getDescription(),
                d.getPermission(),
                d.getTheme(),
                spec.getRefreshIntervalSeconds() != null ? spec.getRefreshIntervalSeconds() : 0,
                d.getStatus(),
                d.getCurrentVersion(),
                Boolean.TRUE.equals(d.getMountMenu()),
                d.getMenuIcon(),
                d.getMenuOrder(),
                spec.getGlobalFilters(),
                spec.getWidgets(),
                authorizedRoleIds,
                d.getPublishedAt(),
                d.getUpdatedAt()
        );
    }

    /** 看板管理分页摘要视图 */
    public record DashboardSummaryVO(
            Long id,
            String code,
            String title,
            String description,
            String permission,
            String theme,
            String status,
            Integer currentVersion,
            boolean mountMenu,
            LocalDateTime publishedAt,
            LocalDateTime updatedAt
    ) {
    }

    /** 看板完整编辑详情视图 */
    public record DashboardDetailManageVO(
            Long id,
            String code,
            String title,
            String description,
            String permission,
            String theme,
            int refreshIntervalSeconds,
            String status,
            Integer currentVersion,
            boolean mountMenu,
            String menuIcon,
            Integer menuOrder,
            List<DashboardSpec.GlobalFilterDef> globalFilters,
            List<DashboardSpec.WidgetSpec> widgets,
            List<Long> authorizedRoleIds,
            LocalDateTime publishedAt,
            LocalDateTime updatedAt
    ) {
    }

    /** 看板新增/保存草稿请求 */
    public record DashboardSaveReq(
            String code,
            @NotBlank(message = "看板标题不能为空") String title,
            String description,
            String permission,
            String theme,
            Integer refreshIntervalSeconds,
            Boolean mountMenu,
            String menuIcon,
            Integer menuOrder,
            List<DashboardSpec.GlobalFilterDef> globalFilters,
            List<DashboardSpec.WidgetSpec> widgets
    ) {
    }

    /** 发布看板与角色授权请求 */
    public record PublishDashboardReq(
            String remark,
            Boolean mountMenu,
            String menuIcon,
            Integer menuOrder,
            String permission,
            List<Long> authorizedRoleIds
    ) {
    }

    /** 复制看板请求 */
    public record CloneDashboardReq(
            @NotBlank(message = "新看板编码不能为空") String newCode,
            String newTitle
    ) {
    }

    /** 导入看板 JSON 请求 */
    public record ImportDashboardJsonReq(
            @NotBlank(message = "JSON 配置内容不能为空") String configJson,
            String code,
            String title
    ) {
    }

    /** 画布单组件实时预览请求 */
    public record PreviewWidgetReq(
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters
    ) {
    }

    /** 已发布报表下拉选项 */
    public record PublishedReportOptionVO(
            String code,
            String title,
            String datasetCode,
            String reportType
    ) {
    }
}
