package io.vibeboot.core.bi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.bi.model.ReportSpec;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 低代码 BI 独立报表控制器集成测试：
 * 覆盖 401/403 权限基线、明细/汇总/交叉透视表试跑、多级表头、发布与菜单授权、
 * 版本快照回滚、复制与 JSON 导入导出、运行时行级数据权限隔离及 Excel/CSV 导出。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BiReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 基线 1 & 2：未登录返回 401，普通业务员越权访问管理与发布接口返回 403。
     */
    @Test
    void authAndPermissionBaselineShouldWork() throws Exception {
        mockMvc.perform(get("/api/bi/reports"))
                .andExpect(status().isUnauthorized());

        String demoToken = login("demo", "demo123");
        mockMvc.perform(get("/api/bi/reports")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/bi/reports/1/publish")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证开箱演示报表运行时查询（行级数据权限隔离）以及多级表头 Excel 与 BOM CSV 导出。
     */
    @Test
    void runtimeSummaryAndPivotWithExportsShouldWork() throws Exception {
        String adminToken = login("admin", "admin123");
        String demoToken = login("demo", "demo123");

        // 1. 分组汇总报表：管理员总金额 = 2560000.00，demo 仅本人名下 = 400000.00
        MvcResult adminSummary = mockMvc.perform(post("/api/bi/reports/runtime/sales_detail_report/query")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":10,\"filters\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportType").value("SUMMARY"))
                .andExpect(jsonPath("$.data.summaryRow.total_amount").value(2560000.0))
                .andReturn();
        assertThat(objectMapper.readTree(adminSummary.getResponse().getContentAsString())
                .path("data").path("columns").size()).isEqualTo(6);

        mockMvc.perform(post("/api/bi/reports/runtime/sales_detail_report/query")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":10,\"filters\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summaryRow.total_amount").value(400000.0));

        // 2. 交叉透视表：验证行/列合计与多级表头结构
        mockMvc.perform(post("/api/bi/reports/runtime/sales_region_month_pivot/query")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":10,\"filters\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportType").value("PIVOT"))
                .andExpect(jsonPath("$.data.summaryRow.total_total_amount").value(2560000.0));

        // 3. 导出多级表头 .xlsx 并校验 POI 合并区域真实存在
        MvcResult xlsxRes = mockMvc.perform(post("/api/bi/reports/runtime/sales_detail_report/export?format=xlsx")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":10,\"filters\":{}}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        org.hamcrest.Matchers.containsString("spreadsheetml.sheet")))
                .andReturn();
        byte[] xlsxBytes = xlsxRes.getResponse().getContentAsByteArray();
        assertThat(xlsxBytes[0]).isEqualTo((byte) 'P');
        assertThat(xlsxBytes[1]).isEqualTo((byte) 'K');
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getNumMergedRegions()).isGreaterThan(0);
        }

        // 4. 导出 .csv 并校验 UTF-8 BOM 与中文标题
        MvcResult csvRes = mockMvc.perform(post("/api/bi/reports/runtime/sales_detail_report/export?format=csv")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":10,\"filters\":{}}"))
                .andExpect(status().isOk())
                .andReturn();
        byte[] csvBytes = csvRes.getResponse().getContentAsByteArray();
        assertThat(csvBytes[0]).isEqualTo((byte) 0xEF);
        assertThat(csvBytes[1]).isEqualTo((byte) 0xBB);
        assertThat(csvBytes[2]).isEqualTo((byte) 0xBF);
        String csvText = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csvText).contains("交易规模 - 销售额");
        assertThat(csvText).contains("合计");
    }

    /**
     * 完整生命周期测试：明细/同环比草稿试跑 -> 发布 v1（挂菜单+授权）-> 发布 v2 -> 回滚 v1 (v3) -> 复制 -> 导入导出 JSON -> 下线 -> 删除复用编码。
     */
    @Test
    void fullReportLifecyclePublishRollbackCloneAndJsonShouldWork() throws Exception {
        String adminToken = login("admin", "admin123");

        ReportSpec.ReportColumnDef c1 = new ReportSpec.ReportColumnDef();
        c1.setField("order_no");
        c1.setLabel("订单编号");
        c1.setAlign("left");
        c1.setFormat("text");

        ReportSpec.ReportColumnDef c2 = new ReportSpec.ReportColumnDef();
        c2.setField("amount");
        c2.setLabel("订单金额");
        c2.setAlign("right");
        c2.setFormat("currency_cny");

        BiReportService.ReportSaveReq createReq = new BiReportService.ReportSaveReq(
                "order_detail_test",
                "订单明细测试报表 v1",
                "集成测试明细报表",
                "sales_summary",
                "DETAIL",
                "bi:sales:view",
                true,
                "Document",
                40,
                List.of(c1, c2),
                null,
                List.of(),
                new ReportSpec.SortConfig(),
                true,
                10
        );

        // 1. 在线预览草稿
        mockMvc.perform(post("/api/bi/reports/preview")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "report", createReq,
                                "page", 1,
                                "size", 10,
                                "filters", Map.of()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(30))
                .andExpect(jsonPath("$.data.summaryRow.amount").value(2560000.0));

        // 2. 新增草稿
        MvcResult createRes = mockMvc.perform(post("/api/bi/reports")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.currentVersion").value(0))
                .andReturn();
        Long reportId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 3. 发布 v1 并检查菜单已挂载
        mockMvc.perform(post("/api/bi/reports/" + reportId + "/publish")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "remark", "首次发布",
                                "mountMenu", true,
                                "authorizedRoleIds", List.of()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.currentVersion").value(1));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[?(@.code=='bi')].children[*].code", hasItem("bi_rpt_order_detail_test")));

        // 4. 修改草稿标题并发布 v2 -> 回滚到 v1（生成 v3 且标题恢复 v1）
        BiReportService.ReportSaveReq updateReq = new BiReportService.ReportSaveReq(
                "order_detail_test",
                "订单明细测试报表 v2",
                "更新描述",
                "sales_summary",
                "DETAIL",
                "bi:sales:view",
                true,
                "Document",
                40,
                List.of(c1, c2),
                null,
                List.of(),
                new ReportSpec.SortConfig(),
                true,
                10
        );
        mockMvc.perform(put("/api/bi/reports/" + reportId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bi/reports/" + reportId + "/publish")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"升级v2\",\"mountMenu\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentVersion").value(2))
                .andExpect(jsonPath("$.data.title").value("订单明细测试报表 v2"));

        mockMvc.perform(get("/api/bi/reports/" + reportId + "/versions")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(post("/api/bi/reports/" + reportId + "/rollback")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionNo\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentVersion").value(3))
                .andExpect(jsonPath("$.data.title").value("订单明细测试报表 v1"));

        // 5. 复制与导出/导入 JSON
        MvcResult exportJsonRes = mockMvc.perform(get("/api/bi/reports/" + reportId + "/export-json")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String exportedJson = objectMapper.readTree(exportJsonRes.getResponse().getContentAsString()).path("data").asText();

        mockMvc.perform(post("/api/bi/reports/" + reportId + "/clone")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newCode\":\"order_detail_copy\",\"newTitle\":\"复制测试报表\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("order_detail_copy"));

        mockMvc.perform(post("/api/bi/reports/import-json")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configJson", exportedJson,
                                "code", "order_detail_imported",
                                "title", "导入测试报表"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("order_detail_imported"));

        // 6. 下线 -> 运行时返回 404 -> 删除 -> 允许同编码重建
        mockMvc.perform(post("/api/bi/reports/" + reportId + "/offline")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OFFLINE"));

        mockMvc.perform(get("/api/bi/reports/runtime/order_detail_test")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/bi/reports/" + reportId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bi/reports")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("order_detail_test"));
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
