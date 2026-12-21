package io.vibeboot.core.bi;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.bi.entity.BiDatasetEntity;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.repository.BiDatasetRepository;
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
 * 低代码 BI 数据集管理服务：
 * 负责数据集的持久化管理、结构化建模校验（表/SQL 安全、衍生公式合法性）以及运行时 {@link DatasetSpec} 加载。
 */
@Service
@RequiredArgsConstructor
public class BiDatasetService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{1,63}$");
    private static final Set<String> ALLOWED_AGGS = Set.of("SUM", "COUNT", "COUNT_DISTINCT", "AVG", "MIN", "MAX");
    private static final Set<String> ALLOWED_FILTER_TYPES = Set.of("text", "select", "date_range", "number_range");

    private final BiDatasetRepository datasetRepository;
    private final BiMetadataService metadataService;
    private final ObjectMapper objectMapper;

    /**
     * 分页查询数据集列表（默认每页 10 条，按更新时间与主键倒序）。
     *
     * @param page       页码（从 1 开始）
     * @param size       每页条数
     * @param keyword    编码或名称关键字
     * @param sourceType 来源类型（table / safe_sql）
     * @param status     状态（ACTIVE / DISABLED）
     * @return 数据集分页视图结果
     */
    @Transactional(readOnly = true)
    public PageResult<DatasetSummaryVO> page(
            int page,
            int size,
            String keyword,
            String sourceType,
            String status
    ) {
        Specification<BiDatasetEntity> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim().toLowerCase() + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("name")), like)
                ));
            }
            if (StringUtils.hasText(sourceType)) {
                preds.add(cb.equal(root.get("sourceType"), sourceType.trim()));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Page<BiDatasetEntity> result = datasetRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")))
        );
        return PageResult.from(result.map(this::toSummaryVO));
    }

    /**
     * 查询全部启用状态的数据集简要选项列表（供报表与看板配置器下拉选择）。
     *
     * @return 启用数据集选项列表
     */
    @Transactional(readOnly = true)
    public List<DatasetOptionVO> listOptions() {
        return datasetRepository.findAllByStatusOrderByUpdatedAtDescIdDesc("ACTIVE").stream()
                .map(e -> {
                    DatasetSpec spec = toSpec(e);
                    return new DatasetOptionVO(
                            e.getId(),
                            e.getCode(),
                            e.getName(),
                            e.getPermission(),
                            spec.getPrimaryDateField(),
                            spec.getDimensions(),
                            spec.getMetrics(),
                            spec.getFilters()
                    );
                })
                .toList();
    }

    /**
     * 根据主键 ID 查询数据集完整建模详情。
     *
     * @param id 数据集主键 ID
     * @return 数据集详情视图
     */
    @Transactional(readOnly = true)
    public DatasetDetailVO getById(Long id) {
        BiDatasetEntity entity = datasetRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "数据集不存在"));
        return toDetailVO(entity);
    }

    /**
     * 根据唯一编码加载数据集运行时定义模型（仅允许加载启用状态的数据集）。
     *
     * @param code 数据集编码
     * @return 数据集运行时模型
     */
    @Transactional(readOnly = true)
    public DatasetSpec getSpecByCode(String code) {
        BiDatasetEntity entity = datasetRepository.findByCode(code)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "数据集不存在: " + code));
        if (!"ACTIVE".equalsIgnoreCase(entity.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数据集已停用: " + code);
        }
        return toSpec(entity);
    }

    /**
     * 新增数据集并执行建模合法性校验。
     *
     * @param req 数据集保存请求
     * @return 新增后的数据集详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DatasetDetailVO create(DatasetSaveReq req) {
        String code = normalizeCode(req.code());
        if (datasetRepository.existsByCode(code)) {
            throw new BizException(ErrorCode.CONFLICT, "数据集编码已存在: " + code);
        }
        DatasetSpec spec = buildValidatedSpec(code, req);
        BiDatasetEntity entity = new BiDatasetEntity();
        applyToEntity(entity, code, req, spec);
        return toDetailVO(datasetRepository.save(entity));
    }

    /**
     * 更新已有数据集（不允许修改唯一编码）。
     *
     * @param id  数据集主键 ID
     * @param req 数据集保存请求
     * @return 更新后的数据集详情
     */
    @Transactional(rollbackFor = Exception.class)
    public DatasetDetailVO update(Long id, DatasetSaveReq req) {
        BiDatasetEntity entity = datasetRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "数据集不存在"));
        DatasetSpec spec = buildValidatedSpec(entity.getCode(), req);
        applyToEntity(entity, entity.getCode(), req, spec);
        return toDetailVO(datasetRepository.save(entity));
    }

    /**
     * 逻辑删除数据集，并在原编码后追加归档后缀以便后续重建同名编码。
     *
     * @param id 数据集主键 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        BiDatasetEntity entity = datasetRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "数据集不存在"));
        entity.setCode(entity.getCode() + "_del_" + entity.getId());
        entity.setDeleted(true);
        datasetRepository.save(entity);
    }

    /**
     * 将外部提交的数据集保存请求构造并校验为合法的 {@link DatasetSpec}（亦供未保存前试跑预览调用）。
     *
     * @param req 数据集配置请求
     * @return 校验后的 DatasetSpec
     */
    public DatasetSpec validateAndToSpec(DatasetSaveReq req) {
        String code = StringUtils.hasText(req.code()) ? req.code().trim() : "preview_draft";
        return buildValidatedSpec(code, req);
    }

    /**
     * 将持久化实体还原为完整的 {@link DatasetSpec} 模型。
     *
     * @param entity 数据集实体
     * @return 运行时 DatasetSpec
     */
    public DatasetSpec toSpec(BiDatasetEntity entity) {
        DatasetSpec spec;
        try {
            spec = objectMapper.readValue(entity.getConfigJson(), DatasetSpec.class);
        } catch (JsonProcessingException e) {
            spec = new DatasetSpec();
        }
        spec.setCode(entity.getCode());
        spec.setName(entity.getName());
        spec.setDescription(entity.getDescription());
        spec.setPermission(entity.getPermission());
        spec.setPrimaryDateField(entity.getPrimaryDateField());

        DatasetSpec.SourceConfig src = new DatasetSpec.SourceConfig();
        src.setType(entity.getSourceType());
        src.setTable(entity.getSourceTable());
        src.setSql(entity.getSourceSql());
        spec.setSource(src);

        DatasetSpec.DataScopeConfig ds = new DatasetSpec.DataScopeConfig();
        ds.setEnabled(Boolean.TRUE.equals(entity.getDataScopeEnabled()));
        ds.setDeptColumn(StringUtils.hasText(entity.getDeptColumn()) ? entity.getDeptColumn() : "dept_id");
        ds.setUserColumn(StringUtils.hasText(entity.getUserColumn()) ? entity.getUserColumn() : "owner_id");
        spec.setDataScope(ds);
        return spec;
    }

    private DatasetSpec buildValidatedSpec(String code, DatasetSaveReq req) {
        if (!StringUtils.hasText(req.name())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数据集名称不能为空");
        }
        String sourceType = StringUtils.hasText(req.sourceType()) ? req.sourceType().trim().toLowerCase() : "table";
        DatasetSpec.SourceConfig src = new DatasetSpec.SourceConfig();
        src.setType(sourceType);

        if ("table".equals(sourceType)) {
            if (!StringUtils.hasText(req.sourceTable())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请选择数据集关联的物理表或视图");
            }
            String safeTable = BiSqlGuard.requireSafeTable(req.sourceTable());
            metadataService.listTableColumns(safeTable);
            src.setTable(safeTable);
            src.setSql(null);
        } else if ("safe_sql".equals(sourceType)) {
            String safeSql = BiSqlGuard.validateSafeSql(req.sourceSql());
            src.setTable(null);
            src.setSql(safeSql);
        } else {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的数据源类型: " + sourceType);
        }

        DatasetSpec spec = new DatasetSpec();
        spec.setCode(code);
        spec.setName(req.name().trim());
        spec.setDescription(req.description() != null ? req.description().trim() : null);
        spec.setPermission(StringUtils.hasText(req.permission()) ? req.permission().trim() : "bi:dataset:query");
        spec.setPrimaryDateField(StringUtils.hasText(req.primaryDateField()) ? BiSqlGuard.requireIdentifier(req.primaryDateField()) : null);
        spec.setSource(src);

        DatasetSpec.DataScopeConfig ds = new DatasetSpec.DataScopeConfig();
        ds.setEnabled(req.dataScopeEnabled() == null || req.dataScopeEnabled());
        ds.setDeptColumn(StringUtils.hasText(req.deptColumn()) ? BiSqlGuard.requireIdentifier(req.deptColumn()) : "dept_id");
        ds.setUserColumn(StringUtils.hasText(req.userColumn()) ? BiSqlGuard.requireIdentifier(req.userColumn()) : "owner_id");
        spec.setDataScope(ds);

        List<DatasetSpec.SqlParamDef> sqlParams = req.sqlParams() != null ? req.sqlParams() : List.of();
        for (DatasetSpec.SqlParamDef p : sqlParams) {
            if (StringUtils.hasText(p.getName())) {
                p.setName(BiSqlGuard.requireIdentifier(p.getName()));
            }
        }
        spec.setSqlParams(sqlParams);

        List<DatasetSpec.DimensionDef> dimensions = req.dimensions() != null ? req.dimensions() : List.of();
        Set<String> dimFields = new HashSet<>();
        for (DatasetSpec.DimensionDef dim : dimensions) {
            String field = BiSqlGuard.requireIdentifier(dim.getField());
            if (!dimFields.add(field)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在重复的维度字段编码: " + field);
            }
            if (!StringUtils.hasText(dim.getLabel())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "维度 [" + field + "] 缺少中文名称");
            }
            dim.setField(field);
            dim.setLabel(dim.getLabel().trim());
            if (StringUtils.hasText(dim.getColumn())) {
                dim.setColumn(BiSqlGuard.requireIdentifier(dim.getColumn()));
            }
        }
        spec.setDimensions(dimensions);

        List<DatasetSpec.MetricDef> metrics = req.metrics() != null ? req.metrics() : List.of();
        Set<String> metricFields = new HashSet<>();
        Set<String> baseMetricFields = new HashSet<>();
        for (DatasetSpec.MetricDef m : metrics) {
            String field = BiSqlGuard.requireIdentifier(m.getField());
            if (!metricFields.add(field)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在重复的指标字段编码: " + field);
            }
            if (!StringUtils.hasText(m.getLabel())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "指标 [" + field + "] 缺少中文名称");
            }
            m.setField(field);
            m.setLabel(m.getLabel().trim());
            String kind = StringUtils.hasText(m.getKind()) ? m.getKind().trim().toUpperCase() : "BASE";
            m.setKind(kind);
            if ("BASE".equals(kind)) {
                String agg = m.getAgg() != null ? m.getAgg().trim().toUpperCase() : "";
                if (!ALLOWED_AGGS.contains(agg)) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "指标 [" + field + "] 使用了不支持的聚合函数: " + m.getAgg());
                }
                m.setAgg(agg);
                m.setColumn(BiSqlGuard.requireIdentifier(m.getColumn()));
                if (m.getConditions() != null) {
                    for (DatasetSpec.MetricCondition c : m.getConditions()) {
                        if (StringUtils.hasText(c.getColumn())) {
                            c.setColumn(BiSqlGuard.requireIdentifier(c.getColumn()));
                        }
                    }
                }
                baseMetricFields.add(field);
            } else if (!"DERIVED".equals(kind)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "不支持的指标类型: " + kind);
            }
        }
        for (DatasetSpec.MetricDef m : metrics) {
            if ("DERIVED".equals(m.getKind())) {
                DerivedMetricEvaluator.validateExpression(m.getExpression(), baseMetricFields);
            }
        }
        spec.setMetrics(metrics);

        List<DatasetSpec.FilterDef> filters = req.filters() != null ? req.filters() : List.of();
        Set<String> filterFields = new HashSet<>();
        for (DatasetSpec.FilterDef f : filters) {
            String field = BiSqlGuard.requireIdentifier(f.getField());
            if (!filterFields.add(field)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在重复的筛选器字段编码: " + field);
            }
            if (!StringUtils.hasText(f.getLabel())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "筛选器 [" + field + "] 缺少中文标签");
            }
            if (!ALLOWED_FILTER_TYPES.contains(f.getType())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "不支持的筛选器类型: " + f.getType());
            }
            f.setField(field);
            f.setLabel(f.getLabel().trim());
            if (StringUtils.hasText(f.getColumn())) {
                f.setColumn(BiSqlGuard.requireIdentifier(f.getColumn()));
            }
        }
        spec.setFilters(filters);
        return spec;
    }

    private void applyToEntity(
            BiDatasetEntity entity,
            String code,
            DatasetSaveReq req,
            DatasetSpec spec
    ) {
        entity.setCode(code);
        entity.setName(spec.getName());
        entity.setDescription(spec.getDescription());
        entity.setSourceType(spec.getSource().getType());
        entity.setSourceTable(spec.getSource().getTable());
        entity.setSourceSql(spec.getSource().getSql());
        entity.setPermission(spec.getPermission());
        entity.setPrimaryDateField(spec.getPrimaryDateField());
        entity.setDataScopeEnabled(spec.getDataScope().isEnabled());
        entity.setDeptColumn(spec.getDataScope().getDeptColumn());
        entity.setUserColumn(spec.getDataScope().getUserColumn());
        entity.setStatus(StringUtils.hasText(req.status()) ? req.status().trim().toUpperCase() : "ACTIVE");
        try {
            Map<String, Object> configPayload = new LinkedHashMap<>();
            configPayload.put("sqlParams", spec.getSqlParams());
            configPayload.put("dimensions", spec.getDimensions());
            configPayload.put("metrics", spec.getMetrics());
            configPayload.put("filters", spec.getFilters());
            entity.setConfigJson(objectMapper.writeValueAsString(configPayload));
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "序列化数据集配置失败", e.getMessage());
        }
    }

    private String normalizeCode(String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数据集编码不能为空");
        }
        String code = rawCode.trim().toLowerCase();
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数据集编码仅允许小写字母、数字和下划线，且以字母开头（2~64位）");
        }
        return code;
    }

    private DatasetSummaryVO toSummaryVO(BiDatasetEntity e) {
        DatasetSpec spec = toSpec(e);
        String sourceSummary = "table".equalsIgnoreCase(e.getSourceType())
                ? e.getSourceTable()
                : "自定义 SQL";
        return new DatasetSummaryVO(
                e.getId(),
                e.getCode(),
                e.getName(),
                e.getDescription(),
                e.getSourceType(),
                sourceSummary,
                e.getPermission(),
                Boolean.TRUE.equals(e.getDataScopeEnabled()),
                spec.getDimensions().size(),
                spec.getMetrics().size(),
                e.getStatus(),
                e.getUpdatedAt()
        );
    }

    private DatasetDetailVO toDetailVO(BiDatasetEntity e) {
        DatasetSpec spec = toSpec(e);
        return new DatasetDetailVO(
                e.getId(),
                e.getCode(),
                e.getName(),
                e.getDescription(),
                e.getSourceType(),
                e.getSourceTable(),
                e.getSourceSql(),
                e.getPermission(),
                e.getPrimaryDateField(),
                Boolean.TRUE.equals(e.getDataScopeEnabled()),
                e.getDeptColumn(),
                e.getUserColumn(),
                e.getStatus(),
                spec.getSqlParams(),
                spec.getDimensions(),
                spec.getMetrics(),
                spec.getFilters(),
                e.getUpdatedAt()
        );
    }

    /** 数据集分页列表视图对象 */
    public record DatasetSummaryVO(
            Long id,
            String code,
            String name,
            String description,
            String sourceType,
            String sourceSummary,
            String permission,
            boolean dataScopeEnabled,
            int dimensionCount,
            int metricCount,
            String status,
            LocalDateTime updatedAt
    ) {
    }

    /** 数据集下拉选项视图对象 */
    public record DatasetOptionVO(
            Long id,
            String code,
            String name,
            String permission,
            String primaryDateField,
            List<DatasetSpec.DimensionDef> dimensions,
            List<DatasetSpec.MetricDef> metrics,
            List<DatasetSpec.FilterDef> filters
    ) {
    }

    /** 数据集完整详情视图对象 */
    public record DatasetDetailVO(
            Long id,
            String code,
            String name,
            String description,
            String sourceType,
            String sourceTable,
            String sourceSql,
            String permission,
            String primaryDateField,
            boolean dataScopeEnabled,
            String deptColumn,
            String userColumn,
            String status,
            List<DatasetSpec.SqlParamDef> sqlParams,
            List<DatasetSpec.DimensionDef> dimensions,
            List<DatasetSpec.MetricDef> metrics,
            List<DatasetSpec.FilterDef> filters,
            LocalDateTime updatedAt
    ) {
    }

    /** 数据集新增/修改请求对象 */
    public record DatasetSaveReq(
            String code,
            @NotBlank(message = "数据集名称不能为空") String name,
            String description,
            @NotBlank(message = "来源类型不能为空") String sourceType,
            String sourceTable,
            String sourceSql,
            String permission,
            String primaryDateField,
            Boolean dataScopeEnabled,
            String deptColumn,
            String userColumn,
            String status,
            List<DatasetSpec.SqlParamDef> sqlParams,
            List<DatasetSpec.DimensionDef> dimensions,
            List<DatasetSpec.MetricDef> metrics,
            List<DatasetSpec.FilterDef> filters
    ) {
    }
}
