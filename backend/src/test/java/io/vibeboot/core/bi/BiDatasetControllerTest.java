package io.vibeboot.core.bi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.bi.model.DatasetSpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 低代码 BI 数据集管理控制器集成测试：
 * 覆盖 401 未登录、403 越权、400/403 安全规则拦截、元数据探测、safe_sql 参数绑定试跑、衍生指标防除零与完整 CRUD 闭环。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BiDatasetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 基线 1：未登录访问数据集接口应返回 401。
     */
    @Test
    void unauthenticatedAccessShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/bi/datasets"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 基线 2：普通业务员越权访问数据集配置与元数据探测接口应返回 403。
     */
    @Test
    void unauthorizedUserShouldReturn403() throws Exception {
        String demoToken = login("demo", "demo123");

        mockMvc.perform(get("/api/bi/datasets")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/bi/datasets/meta/tables")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());
    }

    /**
     * 基线 3：敏感表访问、非 SELECT 语句与非法衍生公式必须被严格拦截。
     */
    @Test
    void invalidOrUnsafeDatasetConfigShouldBeRejected() throws Exception {
        String adminToken = login("admin", "admin123");

        // 禁止选择 sys_user 等敏感系统表
        BiDatasetService.DatasetSaveReq sysTableReq = buildSafeSqlReq("bad_sys_table", "table", "sys_user", null, List.of(), List.of());
        mockMvc.perform(post("/api/bi/datasets")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sysTableReq)))
                .andExpect(status().isForbidden());

        // 禁止 safe_sql 传入非 SELECT 语句
        BiDatasetService.DatasetSaveReq dmlSqlReq = buildSafeSqlReq(
                "bad_dml_sql", "safe_sql", null, "DELETE FROM biz_sample_order", List.of(), List.of()
        );
        mockMvc.perform(post("/api/bi/datasets")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dmlSqlReq)))
                .andExpect(status().isForbidden());

        // 衍生公式引用不存在的基础指标应返回 400
        DatasetSpec.MetricDef badDerived = new DatasetSpec.MetricDef();
        badDerived.setField("bad_ratio");
        badDerived.setKind("DERIVED");
        badDerived.setExpression("${not_exist_metric} / 10");
        badDerived.setLabel("非法比例");
        badDerived.setFormat("percent");

        BiDatasetService.DatasetSaveReq badFormulaReq = buildSafeSqlReq(
                "bad_formula_ds", "table", "biz_sample_order", null, List.of(), List.of(badDerived)
        );
        mockMvc.perform(post("/api/bi/datasets")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badFormulaReq)))
                .andExpect(status().isBadRequest());
    }

    /**
     * 基线 4：管理员完成元数据探测、safe_sql 参数绑定试跑（含衍生防除零与同环比）及完整 CRUD + 删除后编码复用闭环。
     */
    @Test
    void adminShouldCompleteMetadataInspectPreviewAndCrudLifecycle() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. 探测主库业务表：应包含 biz_sample_order，且屏蔽 sys_user / bi_dataset
        mockMvc.perform(get("/api/bi/datasets/meta/tables")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].tableName", hasItem("biz_sample_order")))
                .andExpect(jsonPath("$.data[*].tableName", not(hasItem("sys_user"))))
                .andExpect(jsonPath("$.data[*].tableName", not(hasItem("bi_dataset"))));

        mockMvc.perform(get("/api/bi/datasets/meta/tables/biz_sample_order/columns")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].columnName", hasItem("amount")));

        // 2. 校验并探测带参数占位符的 safe_sql
        String sql = "SELECT region, customer_name, amount, status, order_date, dept_id, owner_id "
                + "FROM biz_sample_order WHERE deleted = false AND amount >= :minAmount";
        DatasetSpec.SqlParamDef minParam = new DatasetSpec.SqlParamDef();
        minParam.setName("minAmount");
        minParam.setLabel("最低金额");
        minParam.setType("NUMBER");
        minParam.setDefaultValue("50000");

        mockMvc.perform(post("/api/bi/datasets/meta/inspect-sql")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("sql", sql, "sqlParams", List.of(minParam)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].columnName", hasItem("region")))
                .andExpect(jsonPath("$.data[*].columnName", hasItem("amount")));

        // 3. 构造 safe_sql 数据集（含 COUNT_DISTINCT、条件聚合与除零安全保护的衍生指标）
        DatasetSpec.DimensionDef regionDim = new DatasetSpec.DimensionDef();
        regionDim.setField("region");
        regionDim.setColumn("region");
        regionDim.setLabel("销售大区");

        DatasetSpec.MetricDef sumAmount = new DatasetSpec.MetricDef();
        sumAmount.setField("sum_amount");
        sumAmount.setKind("BASE");
        sumAmount.setAgg("SUM");
        sumAmount.setColumn("amount");
        sumAmount.setLabel("大额订单总额");
        sumAmount.setFormat("currency_cny");

        DatasetSpec.MetricDef zeroSafeRatio = new DatasetSpec.MetricDef();
        zeroSafeRatio.setField("zero_safe_ratio");
        zeroSafeRatio.setKind("DERIVED");
        zeroSafeRatio.setExpression("${sum_amount} / 0");
        zeroSafeRatio.setLabel("除零保护测试率");
        zeroSafeRatio.setFormat("percent");

        DatasetSpec.FilterDef dateFilter = new DatasetSpec.FilterDef();
        dateFilter.setField("order_date");
        dateFilter.setColumn("order_date");
        dateFilter.setLabel("下单日期");
        dateFilter.setType("date_range");

        BiDatasetService.DatasetSaveReq createReq = new BiDatasetService.DatasetSaveReq(
                "high_value_orders",
                "高额订单专题数据集",
                "测试 safe_sql 动态参数与衍生指标防除零",
                "safe_sql",
                null,
                sql,
                "bi:sales:view",
                "order_date",
                true,
                "dept_id",
                "owner_id",
                "ACTIVE",
                List.of(minParam),
                List.of(regionDim),
                List.of(sumAmount, zeroSafeRatio),
                List.of(dateFilter)
        );

        // 4. 在线试跑预览（AGGREGATED + MOM 同环比）
        MvcResult previewRes = mockMvc.perform(post("/api/bi/datasets/preview")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dataset", createReq,
                                "mode", "AGGREGATED",
                                "compareType", "MOM",
                                "filters", Map.of("order_date", List.of("2026-12-01", "2026-12-31"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpis").isNotEmpty())
                .andExpect(jsonPath("$.data.rows").isNotEmpty())
                .andReturn();
        JsonNode previewJson = objectMapper.readTree(previewRes.getResponse().getContentAsString()).path("data");
        assertThat(previewJson.path("kpis").get(1).path("value").asDouble()).isEqualTo(0.0);

        // 5. 新增保存 -> 分页查询 -> 更新 -> 删除 -> 同编码重建
        MvcResult createRes = mockMvc.perform(post("/api/bi/datasets")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("high_value_orders"))
                .andReturn();
        Long id = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(get("/api/bi/datasets")
                        .param("page", "1")
                        .param("size", "10")
                        .param("keyword", "high_value_orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].code").value("high_value_orders"));

        BiDatasetService.DatasetSaveReq updateReq = new BiDatasetService.DatasetSaveReq(
                "high_value_orders",
                "高额订单专题数据集（已更新）",
                createReq.description(),
                createReq.sourceType(),
                createReq.sourceTable(),
                createReq.sourceSql(),
                createReq.permission(),
                createReq.primaryDateField(),
                createReq.dataScopeEnabled(),
                createReq.deptColumn(),
                createReq.userColumn(),
                createReq.status(),
                createReq.sqlParams(),
                createReq.dimensions(),
                createReq.metrics(),
                createReq.filters()
        );
        mockMvc.perform(put("/api/bi/datasets/" + id)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("高额订单专题数据集（已更新）"));

        mockMvc.perform(delete("/api/bi/datasets/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 软删除后应允许复用同一编码重建
        mockMvc.perform(post("/api/bi/datasets")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("high_value_orders"));
    }

    private BiDatasetService.DatasetSaveReq buildSafeSqlReq(
            String code,
            String sourceType,
            String sourceTable,
            String sourceSql,
            List<DatasetSpec.DimensionDef> dims,
            List<DatasetSpec.MetricDef> metrics
    ) {
        return new BiDatasetService.DatasetSaveReq(
                code,
                "测试数据集",
                null,
                sourceType,
                sourceTable,
                sourceSql,
                "bi:sales:view",
                null,
                true,
                "dept_id",
                "owner_id",
                "ACTIVE",
                List.of(),
                dims,
                metrics,
                List.of()
        );
    }

    private String login(String username, String password) throws Exception {
        String payload = objectMapper.writeValueAsString(new LoginPayload(username, password));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("token").asText();
    }

    private record LoginPayload(String username, String password) {
    }
}
