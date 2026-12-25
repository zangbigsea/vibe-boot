package io.vibeboot.core.system;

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

import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 在线会话管理与登录安全日志（sys_login_log）集成测试：
 * 覆盖 401/403 权限基线、在线会话脱敏展示与防自踢、强制下线实时生效并提示原因、
 * 登录失败/锁定拦截/主动退出/强制下线全链路安全日志闭环。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SysSessionAndLoginLogTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 基线：未登录返回 401，普通业务员越权访问在线会话与登录日志接口返回 403。
     */
    @Test
    void authBaselineShouldEnforce401And403() throws Exception {
        mockMvc.perform(get("/api/system/sessions"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/system/login-logs"))
                .andExpect(status().isUnauthorized());

        String demoToken = login("demo", "demo123", null, null);
        mockMvc.perform(get("/api/system/sessions")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/system/login-logs")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/system/sessions/fake-session-id")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证在线会话脱敏展示（不泄露原始 Token）、客户端环境解析、防自踢保护与强制下线实时生效。
     */
    @Test
    void onlineSessionListMaskingAndKickoutShouldWork() throws Exception {
        String adminToken = login("admin", "admin123", null, null);
        String aliceToken = login(
                "alice",
                "alice123",
                "10.20.30.40",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
        );

        // 1. 管理员查询 alice 在线会话：验证环境解析与令牌脱敏
        MvcResult aliceSessionRes = mockMvc.perform(get("/api/system/sessions")
                        .param("keyword", "alice")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].username").value("alice"))
                .andExpect(jsonPath("$.data.records[0].ipAddress").value("10.20.30.40"))
                .andExpect(jsonPath("$.data.records[0].os").value("Windows"))
                .andExpect(jsonPath("$.data.records[0].browser").value("Chrome"))
                .andExpect(jsonPath("$.data.records[0].currentSession").value(false))
                .andExpect(jsonPath("$.data.records[0].tokenMasked", containsString("****")))
                .andReturn();

        String aliceResponseBody = aliceSessionRes.getResponse().getContentAsString();
        assertFalse(aliceResponseBody.contains(aliceToken), "在线会话接口绝不能泄露原始 Token");
        String aliceSessionId = objectMapper.readTree(aliceResponseBody)
                .path("data").path("records").get(0).path("sessionId").asText();

        // 2. 防止管理员强制下线自己当前正在使用的会话
        MvcResult adminSessionRes = mockMvc.perform(get("/api/system/sessions")
                        .param("keyword", "admin")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String adminSessionId = findCurrentSessionId(adminSessionRes.getResponse().getContentAsString());
        assertNotNull(adminSessionId, "应找到管理员当前会话");

        mockMvc.perform(delete("/api/system/sessions/" + adminSessionId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 3. 管理员强制下线 alice 会话
        mockMvc.perform(delete("/api/system/sessions/" + aliceSessionId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 4. alice 旧令牌再次访问应立即 401 且提示强制下线
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("强制下线")));

        // 5. alice 被踢会话不应再出现在在线列表，且登录日志中存在 KICKOUT 记录
        mockMvc.perform(get("/api/system/sessions")
                        .param("keyword", "alice")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[*].sessionId", not(hasItem(aliceSessionId))));

        mockMvc.perform(get("/api/system/login-logs")
                        .param("keyword", "alice")
                        .param("eventType", "KICKOUT")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.records[0].status").value("SUCCESS"));
    }

    /**
     * 验证登录失败、主动退出及账号锁定拦截均写入登录安全日志。
     */
    @Test
    void loginFailureLockoutAndLogoutLogsShouldBeRecorded() throws Exception {
        String adminToken = login("admin", "admin123", null, null);

        // 1. 密码错误失败日志
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"wrong_pwd\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/system/login-logs")
                        .param("keyword", "bob")
                        .param("status", "FAILURE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)));

        // 2. 主动退出日志
        String bobToken = login("bob", "bob123", null, null);
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/system/login-logs")
                        .param("keyword", "bob")
                        .param("eventType", "LOGOUT")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.records[0].status").value("SUCCESS"));

        // 3. 锁定拦截日志（测试完毕后立即恢复默认配置并解锁）
        long maxFailId = findConfigIdByKey(adminToken, "security.login.max_failures");
        long charlieId = findUserIdByUsername(adminToken, "charlie");
        try {
            updateConfigValue(adminToken, maxFailId, "security.login.max_failures", "登录失败锁定阈值", "2", "NUMBER", "SECURITY");

            for (int i = 0; i < 2; i++) {
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"charlie\",\"password\":\"bad_pwd\"}"))
                        .andExpect(status().isUnauthorized());
            }

            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"charlie\",\"password\":\"charlie123\"}"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/system/login-logs")
                            .param("keyword", "charlie")
                            .param("status", "LOCKED")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)));
        } finally {
            updateConfigValue(adminToken, maxFailId, "security.login.max_failures", "登录失败锁定阈值", "5", "NUMBER", "SECURITY");
            mockMvc.perform(put("/api/system/users/" + charlieId + "/unlock")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
        }
    }

    private String findCurrentSessionId(String body) throws Exception {
        JsonNode records = objectMapper.readTree(body).path("data").path("records");
        for (JsonNode item : records) {
            if (item.path("currentSession").asBoolean(false)) {
                return item.path("sessionId").asText();
            }
        }
        return null;
    }

    private long findConfigIdByKey(String token, String key) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/system/configs")
                        .param("keyword", key)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode records = objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("records");
        for (JsonNode item : records) {
            if (key.equals(item.path("configKey").asText())) {
                return item.path("id").asLong();
            }
        }
        throw new IllegalStateException("未找到测试系统参数: " + key);
    }

    private long findUserIdByUsername(String token, String username) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/system/users")
                        .param("keyword", username)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode records = objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("records");
        for (JsonNode item : records) {
            if (username.equals(item.path("username").asText())) {
                return item.path("id").asLong();
            }
        }
        throw new IllegalStateException("未找到测试用户: " + username);
    }

    private void updateConfigValue(String token, long id, String key, String name, String val, String type, String group) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "configKey", key,
                "configName", name,
                "configValue", val,
                "valueType", type,
                "configGroup", group,
                "isPublic", false
        ));
        mockMvc.perform(put("/api/system/configs/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private String login(String username, String password, String forwardedFor, String userAgent) throws Exception {
        String payload = objectMapper.writeValueAsString(new LoginPayload(username, password));
        var req = post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload);
        if (forwardedFor != null) {
            req.header("X-Forwarded-For", forwardedFor);
        }
        if (userAgent != null) {
            req.header("User-Agent", userAgent);
        }
        MvcResult result = mockMvc.perform(req)
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("token").asText();
    }

    private record LoginPayload(String username, String password) {
    }
}
