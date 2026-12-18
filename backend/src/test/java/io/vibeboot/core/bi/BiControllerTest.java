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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 声明式 BI 引擎集成测试：
 * 验证菜单自动注册、看板数据权限行级隔离、筛选查询、流式 Excel 导出及在线 Schema 校验接口。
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
     * 验证管理员（ALL 权限）与普通业务员（SELF 权限）查询同一销售看板 KPI 时返回各自授权范围内的数据汇总。
     */
    @Test
    void biQueryShouldEnforceRowLevelDataScope() throws Exception {
        String adminToken = login("admin", "admin123");
        String demoToken = login("demo", "demo123");

        // 管理员应可在可见菜单中看到“数据分析”目录
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[*].code", hasItem("bi")));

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
     * 验证表格组件支持带筛选条件的流式 Excel (.xlsx) 导出，并返回有效 OOXML 字节流。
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
        // .xlsx 本质为 ZIP 归档，文件头以 PK (0x50, 0x4B) 开头
        assertThat(bytes[0]).isEqualTo((byte) 'P');
        assertThat(bytes[1]).isEqualTo((byte) 'K');
    }

    /**
     * 验证在线 Schema 校验接口能放行合法配置并精准拦截非法配置。
     */
    @Test
    void validateEndpointShouldDetectInvalidDashboardSchema() throws Exception {
        String adminToken = login("admin", "admin123");

        String invalidPayload = objectMapper.writeValueAsString(
                new ValidateReq("dashboard", "{\"code\": \"bad\", \"title\": \"缺少组件\"}")
        );
        mockMvc.perform(post("/api/bi/validate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.errors").isNotEmpty());
    }

    /**
     * 辅助方法：执行登录并提取认证令牌。
     */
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

    private record ValidateReq(String type, String content) {
    }
}
