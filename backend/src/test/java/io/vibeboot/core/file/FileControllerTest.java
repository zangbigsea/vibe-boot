package io.vibeboot.core.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 统一安全文件服务控制器集成测试：
 * 验证 401/403 拦截、扩展名白名单与魔数签名校验、合法文件上传→列表→下载→删除闭环。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FileControllerTest {

    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 验证未登录拦截与普通用户越权管理拦截。
     */
    @Test
    void authAndPermissionBaselineShouldWork() throws Exception {
        mockMvc.perform(get("/api/system/files"))
                .andExpect(status().isUnauthorized());

        String demoToken = login("demo", "demo123");
        mockMvc.perform(get("/api/system/files")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证危险脚本扩展名及伪造魔数文件均被安全拦截返回 400。
     */
    @Test
    void unsafeFilesShouldBeRejected() throws Exception {
        String adminToken = login("admin", "admin123");

        MockMultipartFile jspFile = new MockMultipartFile(
                "file", "shell.jsp", "text/plain", "<% out.print(1); %>".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/system/files/upload")
                        .file(jspFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        MockMultipartFile fakePng = new MockMultipartFile(
                "file", "fake.png", "image/png", "not-a-real-png-file".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/system/files/upload")
                        .file(fakePng)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    /**
     * 验证合法 PNG 文件上传、分页查询、字节级下载一致与删除后 404 闭环。
     */
    @Test
    void validPngUploadListDownloadAndDeleteShouldWork() throws Exception {
        String adminToken = login("admin", "admin123");

        MockMultipartFile pngFile = new MockMultipartFile(
                "file", "../evil/path/logo.png", "image/png", VALID_PNG_BYTES
        );
        MvcResult uploadRes = mockMvc.perform(multipart("/api/system/files/upload")
                        .file(pngFile)
                        .param("bizType", "order")
                        .param("bizId", "ORD-001")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalName").value("logo.png"))
                .andExpect(jsonPath("$.data.ext").value("png"))
                .andExpect(jsonPath("$.data.bizType").value("order"))
                .andReturn();

        long fileId = objectMapper.readTree(uploadRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(get("/api/system/files")
                        .param("keyword", "logo.png")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        MvcResult downloadRes = mockMvc.perform(get("/api/system/files/" + fileId + "/download")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn();
        assertThat(downloadRes.getResponse().getContentAsByteArray()).isEqualTo(VALID_PNG_BYTES);

        mockMvc.perform(delete("/api/system/files/" + fileId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/system/files/" + fileId + "/download")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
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
