package io.vibeboot.core.bi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 声明式 BI 配置注册中心：
 * 启动时扫描 {@code classpath*:bi/datasets/*.dataset.yml} 与 {@code classpath*:bi/dashboards/*.dashboard.json}，
 * 并基于 JSON Schema 与字段引用完整性执行严格校验。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BiRegistry {

    private final ObjectMapper objectMapper;
    private final YAMLMapper yamlMapper = new YAMLMapper();

    private final Map<String, DatasetSpec> datasets = new LinkedHashMap<>();
    private final Map<String, DashboardSpec> dashboards = new LinkedHashMap<>();

    private JsonSchema datasetSchema;
    private JsonSchema dashboardSchema;

    /**
     * 初始化加载 JSON Schema 并扫描注册全部数据集与看板配置。
     */
    @PostConstruct
    public void init() {
        loadSchemas();
        loadDatasets();
        loadDashboards();
    }

    /**
     * 加载内置数据集与看板 JSON Schema 校验器。
     */
    private void loadSchemas() {
        JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
        try (InputStream dsIn = getClass().getResourceAsStream("/bi/schemas/dataset.schema.json");
             InputStream dbIn = getClass().getResourceAsStream("/bi/schemas/dashboard.schema.json")) {
            if (dsIn == null || dbIn == null) {
                throw new IllegalStateException("缺少内置 BI JSON Schema 文件（/bi/schemas/）");
            }
            this.datasetSchema = factory.getSchema(objectMapper.readTree(dsIn));
            this.dashboardSchema = factory.getSchema(objectMapper.readTree(dbIn));
        } catch (IOException e) {
            throw new IllegalStateException("加载 BI JSON Schema 失败", e);
        }
    }

    /**
     * 扫描并校验全部 {@code *.dataset.yml} 数据集文件。
     */
    private void loadDatasets() {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        try {
            Resource[] resources = resolver.getResources("classpath*:bi/datasets/*.dataset.yml");
            for (Resource res : resources) {
                String content = res.getContentAsString(StandardCharsets.UTF_8);
                JsonNode node = yamlMapper.readTree(content);
                Set<ValidationMessage> errors = datasetSchema.validate(node);
                if (!errors.isEmpty()) {
                    throw new IllegalStateException("数据集配置校验失败 [" + res.getFilename() + "]: " + errors);
                }
                DatasetSpec spec = yamlMapper.treeToValue(node, DatasetSpec.class);
                datasets.put(spec.getCode(), spec);
                log.info("已加载声明式 BI 数据集 [{}] ({})", spec.getCode(), spec.getName());
            }
        } catch (IOException e) {
            throw new IllegalStateException("扫描 BI 数据集配置文件失败", e);
        }
    }

    /**
     * 扫描、校验并交叉检查全部 {@code *.dashboard.json} 看板文件。
     */
    private void loadDashboards() {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        try {
            Resource[] resources = resolver.getResources("classpath*:bi/dashboards/*.dashboard.json");
            for (Resource res : resources) {
                String content = res.getContentAsString(StandardCharsets.UTF_8);
                JsonNode node = objectMapper.readTree(content);
                Set<ValidationMessage> errors = dashboardSchema.validate(node);
                if (!errors.isEmpty()) {
                    throw new IllegalStateException("看板配置校验失败 [" + res.getFilename() + "]: " + errors);
                }
                DashboardSpec spec = objectMapper.treeToValue(node, DashboardSpec.class);
                List<String> refErrors = validateWidgetReferences(spec);
                if (!refErrors.isEmpty()) {
                    throw new IllegalStateException("看板字段引用校验失败 [" + res.getFilename() + "]: " + refErrors);
                }
                dashboards.put(spec.getCode(), spec);
                log.info("已加载声明式 BI 看板 [{}] ({})", spec.getCode(), spec.getTitle());
            }
        } catch (IOException e) {
            throw new IllegalStateException("扫描 BI 看板配置文件失败", e);
        }
    }

    /**
     * 校验看板内所有组件引用的数据集、维度与指标字段是否真实存在。
     *
     * @param spec 看板定义
     * @return 错误消息列表
     */
    public List<String> validateWidgetReferences(DashboardSpec spec) {
        List<String> errors = new ArrayList<>();
        for (DashboardSpec.WidgetSpec w : spec.getWidgets()) {
            DatasetSpec ds = datasets.get(w.getDataset());
            if (ds == null) {
                errors.add("组件 [" + w.getId() + "] 引用的数据集不存在: " + w.getDataset());
                continue;
            }
            Set<String> dimFields = new HashSet<>();
            ds.getDimensions().forEach(d -> dimFields.add(d.getField()));
            Set<String> metricFields = new HashSet<>();
            ds.getMetrics().forEach(m -> metricFields.add(m.getField()));

            if (w.getMetric() != null && !metricFields.contains(w.getMetric())) {
                errors.add("组件 [" + w.getId() + "] 引用的指标不存在: " + w.getMetric());
            }
            if (w.getDimension() != null && !dimFields.contains(w.getDimension())) {
                errors.add("组件 [" + w.getId() + "] 引用的维度不存在: " + w.getDimension());
            }
            if (w.getXAxis() != null && !dimFields.contains(w.getXAxis())) {
                errors.add("组件 [" + w.getId() + "] 引用的 X 轴维度不存在: " + w.getXAxis());
            }
            for (String s : w.getSeries()) {
                if (!metricFields.contains(s)) {
                    errors.add("组件 [" + w.getId() + "] 引用的序列指标不存在: " + s);
                }
            }
            for (String col : w.getColumns()) {
                if (!dimFields.contains(col) && !metricFields.contains(col)) {
                    errors.add("组件 [" + w.getId() + "] 引用的表格列不存在: " + col);
                }
            }
        }
        return errors;
    }

    /**
     * 在线校验自定义看板 JSON 字符串是否符合 Schema 与数据集引用约束。
     *
     * @param rawJson 原始看板 JSON 文本
     * @return 校验结果
     */
    public ValidationResult validateDashboardJson(String rawJson) {
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            List<String> errors = dashboardSchema.validate(node).stream()
                    .map(ValidationMessage::getMessage)
                    .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
            DashboardSpec spec = objectMapper.treeToValue(node, DashboardSpec.class);
            if (errors.isEmpty()) {
                errors.addAll(validateWidgetReferences(spec));
            }
            return new ValidationResult(errors.isEmpty(), errors, spec.getCode(), spec.getTitle());
        } catch (Exception e) {
            return new ValidationResult(false, List.of("JSON 解析失败: " + e.getMessage()), null, null);
        }
    }

    /**
     * 在线校验自定义数据集 YAML 字符串是否符合 Schema 规范。
     *
     * @param rawYaml 原始数据集 YAML 文本
     * @return 校验结果
     */
    public ValidationResult validateDatasetYaml(String rawYaml) {
        try {
            JsonNode node = yamlMapper.readTree(rawYaml);
            List<String> errors = datasetSchema.validate(node).stream()
                    .map(ValidationMessage::getMessage)
                    .toList();
            DatasetSpec spec = yamlMapper.treeToValue(node, DatasetSpec.class);
            return new ValidationResult(errors.isEmpty(), errors, spec.getCode(), spec.getName());
        } catch (Exception e) {
            return new ValidationResult(false, List.of("YAML 解析失败: " + e.getMessage()), null, null);
        }
    }

    /**
     * 获取指定编码的数据集定义，不存在时抛出 404 业务异常。
     *
     * @param code 数据集编码
     * @return 数据集定义
     */
    public DatasetSpec getDataset(String code) {
        DatasetSpec spec = datasets.get(code);
        if (spec == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "数据集不存在: " + code);
        }
        return spec;
    }

    /**
     * 获取指定编码的看板定义，不存在时抛出 404 业务异常。
     *
     * @param code 看板编码
     * @return 看板定义
     */
    public DashboardSpec getDashboard(String code) {
        DashboardSpec spec = dashboards.get(code);
        if (spec == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "看板不存在: " + code);
        }
        return spec;
    }

    /**
     * 获取全部已注册的数据集列表。
     *
     * @return 数据集列表
     */
    public List<DatasetSpec> listDatasets() {
        return List.copyOf(datasets.values());
    }

    /**
     * 获取全部已注册的看板列表。
     *
     * @return 看板列表
     */
    public List<DashboardSpec> listDashboards() {
        return List.copyOf(dashboards.values());
    }

    /**
     * 配置在线校验结果记录。
     *
     * @param valid  是否校验通过
     * @param errors 错误信息列表
     * @param code   解析出的配置编码
     * @param title  解析出的配置标题
     */
    public record ValidationResult(boolean valid, List<String> errors, String code, String title) {
    }
}
