package io.vibeboot.core.auth;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 个人中心资料修改、当前用户改密与管理员重置密码集成测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 验证未登录访问个人资料与修改密码接口返回 401。
     */
    @Test
    void unauthenticatedProfileAndPasswordRequestsShouldReturn401() throws Exception {
        mockMvc.perform(put("/api/auth/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"未登录\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"123456\",\"newPassword\":\"654321\"}"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 验证普通用户可修改自身资料、改密校验（错原密/同密拦截/成功改密并还原），且不可越权重置他人密码。
     */
    @Test
    void profileUpdatePasswordChangeAndAdminResetShouldWork() throws Exception {
        String demoToken = login("demo", "demo123");

        // 1. 修改个人资料并还原
        mockMvc.perform(put("/api/auth/profile")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"华东业务员-测试\",\"email\":\"demo@vibeboot.io\",\"phone\":\"13800001111\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("华东业务员-测试"))
                .andExpect(jsonPath("$.data.email").value("demo@vibeboot.io"))
                .andExpect(jsonPath("$.data.phone").value("13800001111"));

        mockMvc.perform(put("/api/auth/profile")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"华东业务员\",\"email\":\"\",\"phone\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("华东业务员"));

        // 2. 原密码错误 -> 400
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"wrongpwd\",\"newPassword\":\"newpass123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 3. 新旧密码相同 -> 400
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"demo123\",\"newPassword\":\"demo123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 4. 修改密码成功并验证新密码可登录
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"demo123\",\"newPassword\":\"demoNew123\"}"))
                .andExpect(status().isOk());

        String newDemoToken = login("demo", "demoNew123");

        // 5. 普通用户无权重置他人密码 -> 403
        mockMvc.perform(put("/api/system/users/1/reset-password")
                        .header("Authorization", "Bearer " + newDemoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"hacked123\"}"))
                .andExpect(status().isForbidden());

        // 6. 管理员重置 demo 密码还原为 demo123，避免影响其他测试用例
        String adminToken = login("admin", "admin123");
        mockMvc.perform(put("/api/system/users/3/reset-password")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"demo123\"}"))
                .andExpect(status().isOk());

        login("demo", "demo123");
    }

    private String login(String username, String password) throws Exception {
        String payload = objectMapper.writeValueAsString(new LoginPayload(username, password));
        MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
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
