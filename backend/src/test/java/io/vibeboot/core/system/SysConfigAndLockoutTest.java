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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 系统参数配置（sys_config）与登录失败锁定集成测试：
 * 覆盖 401/403 权限基线、公开配置匿名读取与敏感键隔离、参数 CRUD 与类型校验、内置参数防删、
 * 动态密码最小长度实时生效、账号连续失败锁定与管理员手动解锁闭环。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SysConfigAndLockoutTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 基线 1 & 2：未登录返回 401，普通业务员越权访问管理接口返回 403，公开站点接口允许匿名读取且不泄露安全策略键。
     */
    @Test
    void authBaselineAndPublicConfigIsolationShouldWork() throws Exception {
        mockMvc.perform(get("/api/system/configs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/system/configs/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data['site.title']").value("VibeBoot"))
                .andExpect(jsonPath("$.data['site.subtitle']", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data['security.login.max_failures']").doesNotExist());

        String demoToken = login("demo", "demo123");
        mockMvc.perform(get("/api/system/configs")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证系统参数 CRUD、类型校验（BOOLEAN/NUMBER/JSON）、内置参数不可删除、缓存刷新与软删键复用。
     */
    @Test
    void configCrudTypeValidationAndBuiltInProtectionShouldWork() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. 类型校验拦截
        mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"biz.bad.bool\",\"configName\":\"坏布尔\",\"configValue\":\"yes\",\"valueType\":\"BOOLEAN\",\"configGroup\":\"BUSINESS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"biz.bad.num\",\"configName\":\"坏数字\",\"configValue\":\"abc\",\"valueType\":\"NUMBER\",\"configGroup\":\"BUSINESS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"biz.bad.json\",\"configName\":\"坏JSON\",\"configValue\":\"{bad\",\"valueType\":\"JSON\",\"configGroup\":\"BUSINESS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 2. 内置参数不可删除
        long builtInId = findConfigIdByKey(adminToken, "site.title");
        mockMvc.perform(delete("/api/system/configs/" + builtInId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 3. 新增 -> 更新 -> 刷新缓存 -> 删除 -> 同键名重建再清理
        MvcResult createRes = mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"biz.demo.limit\",\"configName\":\"演示上限\",\"configValue\":\"50\",\"valueType\":\"NUMBER\",\"configGroup\":\"BUSINESS\",\"isPublic\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configKey").value("biz.demo.limit"))
                .andReturn();
        long customId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(put("/api/system/configs/" + customId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"biz.demo.limit\",\"configName\":\"演示上限-更新\",\"configValue\":\"100\",\"valueType\":\"NUMBER\",\"configGroup\":\"BUSINESS\",\"isPublic\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configValue").value("100"));

        mockMvc.perform(post("/api/system/configs/refresh-cache")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/system/configs/" + customId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 同键名重建后清理
        MvcResult recreated = mockMvc.perform(post("/api/system/configs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"biz.demo.limit\",\"configName\":\"演示上限重建\",\"configValue\":\"80\",\"valueType\":\"NUMBER\",\"configGroup\":\"BUSINESS\",\"isPublic\":false}"))
                .andExpect(status().isOk())
                .andReturn();
        long recreatedId = objectMapper.readTree(recreated.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mockMvc.perform(delete("/api/system/configs/" + recreatedId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    /**
     * 验证动态密码最小长度、连续登录失败临时锁定（403）及管理员手动解锁恢复登录闭环。
     */
    @Test
    void dynamicPasswordPolicyAndLoginLockoutUnlockShouldWork() throws Exception {
        String adminToken = login("admin", "admin123");

        long minLenId = findConfigIdByKey(adminToken, "security.password.min_length");
        long maxFailId = findConfigIdByKey(adminToken, "security.login.max_failures");
        long lockMinId = findConfigIdByKey(adminToken, "security.login.lock_minutes");

        try {
            // 1. 临时将密码最小长度调整为 8，验证 6 位密码重置被拦截
            updateConfigValue(adminToken, minLenId, "security.password.min_length", "密码最小长度", "8", "NUMBER", "SECURITY");
            mockMvc.perform(put("/api/system/users/5/reset-password")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newPassword\":\"123456\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40001));

            // 2. 将登录失败阈值设为 3 次、锁定 10 分钟
            updateConfigValue(adminToken, maxFailId, "security.login.max_failures", "登录失败锁定阈值", "3", "NUMBER", "SECURITY");
            updateConfigValue(adminToken, lockMinId, "security.login.lock_minutes", "账号临时锁定时长(分钟)", "10", "NUMBER", "SECURITY");

            // 3. 使用 bob 连续输错 3 次密码触发锁定
            for (int i = 0; i < 3; i++) {
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"bob\",\"password\":\"wrong_pwd\"}"))
                        .andExpect(status().isUnauthorized());
            }

            // 4. 第 4 次即使传正确密码 bob123 仍返回 403 锁定提示
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"bob\",\"password\":\"bob123\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40300))
                    .andExpect(jsonPath("$.message", containsString("临时锁定")));

            // 5. 用户列表应实时反映 bob 的锁定状态 locked=true
            MvcResult userListRes = mockMvc.perform(get("/api/system/users")
                            .param("keyword", "bob")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.records[0].locked").value(true))
                    .andReturn();
            long bobId = objectMapper.readTree(userListRes.getResponse().getContentAsString())
                    .path("data").path("records").get(0).path("id").asLong();

            // 6. 管理员手动解除锁定后，bob 立即恢复正常登录
            mockMvc.perform(put("/api/system/users/" + bobId + "/unlock")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());

            login("bob", "bob123");
        } finally {
            // 还原内置默认安全策略，避免影响其他测试用例
            updateConfigValue(adminToken, minLenId, "security.password.min_length", "密码最小长度", "6", "NUMBER", "SECURITY");
            updateConfigValue(adminToken, maxFailId, "security.login.max_failures", "登录失败锁定阈值", "5", "NUMBER", "SECURITY");
            updateConfigValue(adminToken, lockMinId, "security.login.lock_minutes", "账号临时锁定时长(分钟)", "15", "NUMBER", "SECURITY");
        }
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

    private void updateConfigValue(String token, long id, String key, String name, String val, String type, String group) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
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
