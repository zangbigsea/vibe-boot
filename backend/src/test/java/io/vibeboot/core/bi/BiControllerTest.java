package io.vibeboot.core.bi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 低代码 BI 运行时引擎集成测试：
 * 验证双一级菜单自动注册与权限隔离、看板数据权限行级隔离、衍生指标查询及流式 Excel 导出。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 验证管理员与普通业务员的菜单隔离，以及同一销售看板 KPI 的行级数据权限隔离。
     */
    @Test
    void biQueryShouldEnforceMenuAndRowLevelDataScope() throws Exception {
        String adminToken = login("admin", "admin123");
        String demoToken = login("demo", "demo123");

        // 管理员应可见「数据分析」与「BI 设计中心」，且旧校验台 bi_studio 已清理
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[*].code", hasItem("bi")))
                .andExpect(jsonPath("$.data.menus[*].code", hasItem("bi_studio_dir")))
                .andExpect(jsonPath("$.data.menus[*].code", not(hasItem("bi_studio"))));

        // 普通业务员仅可见「数据分析」，不可见「BI 设计中心」
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[*].code", hasItem("bi")))
                .andExpect(jsonPath("$.data.menus[*].code", not(hasItem("bi_studio_dir"))));

        // 管理员拥有全部 6 笔订单权限（总额 = 473000.00）
        MvcResult adminRes = mockMvc.perform(post("/api/bi/query/sales_overview/kpi_revenue")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        double adminTotal = objectMapper.readTree(adminRes.getResponse().getContentAsString())
                .path("data").path("value").asDouble();
        assertThat(adminTotal).isEqualTo(473000.0);

        // demo 仅本人数据权限，仅统计本人名下 2 笔订单（54000 + 42300 = 96300.00）
        MvcResult demoRes = mockMvc.perform(post("/api/bi/query/sales_overview/kpi_revenue")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        double demoTotal = objectMapper.readTree(demoRes.getResponse().getContentAsString())
                .path("data").path("value").asDouble();
        assertThat(demoTotal).isEqualTo(96300.0);
    }

    /**
     * 验证表格组件支持带筛选条件及衍生指标的流式 Excel (.xlsx) 导出。
     */
    @Test
    void exportTableWidgetShouldReturnValidXlsxFile() throws Exception {
        String adminToken = login("admin", "admin123");

        MvcResult result = mockMvc.perform(post("/api/bi/export/sales_overview/table_detail")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"region\": \"EAST\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        org.hamcrest.Matchers.containsString("spreadsheetml.sheet")))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes.length).isGreaterThan(100);
        assertThat(bytes[0]).isEqualTo((byte) 'P');
        assertThat(bytes[1]).isEqualTo((byte) 'K');
    }

    /**
     * 验证报表与看板管理列表接口按权限放行管理员并拦截普通业务员。
     */
    @Test
    void manageListEndpointsShouldEnforcePermissions() throws Exception {
        String adminToken = login("admin", "admin123");
        String demoToken = login("demo", "demo123");

        mockMvc.perform(get("/api/bi/reports/list")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("sales_detail_report"));

        mockMvc.perform(get("/api/bi/dashboards/manage-list")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("sales_overview"));

        mockMvc.perform(get("/api/bi/reports/list")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());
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
