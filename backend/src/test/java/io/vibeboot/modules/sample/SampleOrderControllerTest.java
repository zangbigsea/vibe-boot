package io.vibeboot.modules.sample;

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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 示例订单控制器集成测试：验证鉴权拦截、菜单自动注册、CRUD 全流程与行级数据权限隔离。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SampleOrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 验证未登录请求访问业务接口时返回 401 状态码。
     */
    @Test
    void unauthenticatedAccessShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/sample/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));
    }

    /**
     * 验证超级管理员登录后可见自动注册的业务菜单，并完成完整增删改查闭环。
     */
    @Test
    void adminShouldSeeAutoRegisteredMenuAndCompleteCrudLifecycle() throws Exception {
        String token = login("admin", "admin123");

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[*].code", hasItem("mod_sample_order")));

        mockMvc.perform(get("/api/sample/orders")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(6)));

        String createBody = """
                {
                  "orderNo": "ORD-TEST-999",
                  "customerName": "测试企业有限公司",
                  "region": "EAST",
                  "amount": 18800.00,
                  "status": "PENDING",
                  "orderDate": "2026-12-18",
                  "remark": "自动化集成测试创建"
                }
                """;

        MvcResult created = mockMvc.perform(post("/api/sample/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.orderNo").value("ORD-TEST-999"))
                .andExpect(jsonPath("$.data.orderDate").value(matchesPattern("^\\d{4}-\\d{2}-\\d{2}$")))
                .andExpect(jsonPath("$.data.createdAt").value(matchesPattern("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$")))
                .andReturn();

        long createdId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        String updateBody = """
                {
                  "orderNo": "ORD-TEST-999",
                  "customerName": "测试企业有限公司（已升级）",
                  "region": "SOUTH",
                  "amount": 28800.00,
                  "status": "CONFIRMED",
                  "orderDate": "2026-12-18",
                  "remark": "已更新"
                }
                """;

        mockMvc.perform(put("/api/sample/orders/" + createdId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(delete("/api/sample/orders/" + createdId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/sample/orders/" + createdId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    /**
     * 验证仅本人数据权限用户（demo）只能查询自己名下订单，越权访问他人订单返回 403。
     */
    @Test
    void selfDataScopeUserShouldOnlySeeOwnOrdersAndBeBlockedFromOthers() throws Exception {
        String demoToken = login("demo", "demo123");

        // demo（userId=3）仅拥有 2 条种子订单（ORD-2026-003 和 ORD-2026-004）
        mockMvc.perform(get("/api/sample/orders")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        // 订单 id=1 归属 admin（owner_id=1），demo 越权查询必须返回 403
        mockMvc.perform(get("/api/sample/orders/1")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
    }

    /**
     * 执行测试账号登录并返回认证令牌。
     *
     * @param username 用户名
     * @param password 密码
     * @return 登录令牌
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
}
