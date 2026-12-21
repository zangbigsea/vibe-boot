package io.vibeboot.core.bi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.bi.model.DashboardSpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 低代码 BI 看板管理控制器集成测试：
 * 覆盖 401/403 权限基线、增强组件（KPI 副指标 / 漏斗 / 仪表盘 / 嵌入报表 / 文本 / 多 Tab）校验与试跑、
 * 发布挂菜单与角色授权、版本快照历史回滚、复制、JSON 导入导出、下线与软删除编码复用。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BiDashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 基线 1 & 2：未登录返回 401，低权限业务员越权访问看板管理与发布接口返回 403。
     */
    @Test
    void authAndPermissionBaselineShouldWork() throws Exception {
        mockMvc.perform(get("/api/bi/dashboards/manage"))
                .andExpect(status().isUnauthorized());

        String demoToken = login("demo", "demo123");
        mockMvc.perform(get("/api/bi/dashboards/manage")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/bi/dashboards/manage/1/publish")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    /**
     * 完整生命周期：创建增强组件看板草稿 -> 单组件预览 -> 发布 v1（挂菜单）-> 发布 v2 -> 回滚 v1(v3) -> 复制/导入导出 JSON -> 下线 -> 删除复用编码。
     */
    @Test
    void fullDashboardLifecyclePublishRollbackCloneAndJsonShouldWork() throws Exception {
        String adminToken = login("admin", "admin123");

        DashboardSpec.WidgetSpec kpi = new DashboardSpec.WidgetSpec();
        kpi.setId("kpi_test");
        kpi.setType("kpi");
        kpi.setTitle("总销售额");
        kpi.setDataset("sales_summary");
        kpi.setMetric("total_amount");
        kpi.setSubMetric("completed_amount");
        kpi.getGrid().setColSpan(3);

        DashboardSpec.WidgetSpec gauge = new DashboardSpec.WidgetSpec();
        gauge.setId("gauge_test");
        gauge.setType("gauge");
        gauge.setTitle("成交占比");
        gauge.setDataset("sales_summary");
        gauge.setMetric("completed_rate");
        gauge.setTargetValue(BigDecimal.ONE);
        gauge.getGrid().setColSpan(3);

        DashboardSpec.WidgetSpec funnel = new DashboardSpec.WidgetSpec();
        funnel.setId("funnel_test");
        funnel.setType("funnel");
        funnel.setTitle("状态漏斗");
        funnel.setDataset("sales_summary");
        funnel.setDimension("status");
        funnel.setMetric("order_count");
        funnel.getGrid().setColSpan(6);

        DashboardSpec.WidgetSpec textWidget = new DashboardSpec.WidgetSpec();
        textWidget.setId("text_note");
        textWidget.setType("text");
        textWidget.setTitle("说明");
        textWidget.setTextContent("看板说明文字");
        textWidget.getGrid().setColSpan(12);

        DashboardSpec.WidgetSpec embedRpt = new DashboardSpec.WidgetSpec();
        embedRpt.setId("embed_rpt");
        embedRpt.setType("report");
        embedRpt.setTitle("嵌入汇总表");
        embedRpt.setReportCode("sales_detail_report");
        embedRpt.getGrid().setColSpan(12);

        DashboardSpec.TabPaneSpec pane = new DashboardSpec.TabPaneSpec();
        pane.setId("pane_1");
        pane.setLabel("详情页签");
        pane.setWidgets(List.of(embedRpt, textWidget));

        DashboardSpec.WidgetSpec tabs = new DashboardSpec.WidgetSpec();
        tabs.setId("tabs_test");
        tabs.setType("tabs");
        tabs.setTitle("分组容器");
        tabs.setTabs(List.of(pane));
        tabs.getGrid().setColSpan(12);

        BiDashboardService.DashboardSaveReq createReq = new BiDashboardService.DashboardSaveReq(
                "ops_screen_test",
                "经营大屏测试 v1",
                "阶段三集成测试看板",
                "bi:sales:view",
                "DARK",
                60,
                true,
                "DataAnalysis",
                30,
                List.of(),
                List.of(kpi, gauge, funnel, tabs)
        );

        // 1. 单组件实时预览（校验 KPI 副指标返回）
        mockMvc.perform(post("/api/bi/dashboards/manage/preview-widget")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("widget", kpi, "filters", Map.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.value").value(2560000.0))
                .andExpect(jsonPath("$.data.subLabel").value("已成交金额"));

        // 预览漏斗图
        mockMvc.perform(post("/api/bi/dashboards/manage/preview-widget")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("widget", funnel, "filters", Map.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isNotEmpty());

        // 2. 创建草稿
        MvcResult createRes = mockMvc.perform(post("/api/bi/dashboards/manage")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.currentVersion").value(0))
                .andReturn();
        Long dashId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 3. 发布 v1 并校验菜单已挂载
        mockMvc.perform(post("/api/bi/dashboards/manage/" + dashId + "/publish")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"首次发布\",\"mountMenu\":true,\"authorizedRoleIds\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.currentVersion").value(1));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[?(@.code=='bi')].children[*].code", hasItem("bi_dash_ops_screen_test")));

        // 4. 修改草稿发布 v2 -> 回滚 v1 (生成 v3)
        BiDashboardService.DashboardSaveReq updateReq = new BiDashboardService.DashboardSaveReq(
                "ops_screen_test",
                "经营大屏测试 v2",
                "更新说明",
                "bi:sales:view",
                "LIGHT",
                0,
                true,
                "DataAnalysis",
                30,
                List.of(),
                List.of(kpi, gauge, funnel, tabs)
        );
        mockMvc.perform(put("/api/bi/dashboards/manage/" + dashId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bi/dashboards/manage/" + dashId + "/publish")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"升级v2\",\"mountMenu\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentVersion").value(2))
                .andExpect(jsonPath("$.data.title").value("经营大屏测试 v2"));

        mockMvc.perform(get("/api/bi/dashboards/manage/" + dashId + "/versions")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(post("/api/bi/dashboards/manage/" + dashId + "/rollback")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionNo\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentVersion").value(3))
                .andExpect(jsonPath("$.data.title").value("经营大屏测试 v1"));

        // 5. 导出/导入 JSON 与复制
        MvcResult exportJsonRes = mockMvc.perform(get("/api/bi/dashboards/manage/" + dashId + "/export-json")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String exportedJson = objectMapper.readTree(exportJsonRes.getResponse().getContentAsString()).path("data").asText();

        mockMvc.perform(post("/api/bi/dashboards/manage/" + dashId + "/clone")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newCode\":\"ops_screen_copy\",\"newTitle\":\"复制测试看板\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("ops_screen_copy"));

        mockMvc.perform(post("/api/bi/dashboards/manage/import-json")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configJson", exportedJson,
                                "code", "ops_screen_imported",
                                "title", "导入测试看板"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("ops_screen_imported"));

        // 6. 查询已发布报表选项
        mockMvc.perform(get("/api/bi/dashboards/manage/published-reports")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", hasItem("sales_detail_report")));

        // 7. 下线 -> 删除 -> 同编码重建
        mockMvc.perform(post("/api/bi/dashboards/manage/" + dashId + "/offline")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OFFLINE"));

        mockMvc.perform(get("/api/bi/dashboards/ops_screen_test")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/bi/dashboards/manage/" + dashId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bi/dashboards/manage")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("ops_screen_test"));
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
