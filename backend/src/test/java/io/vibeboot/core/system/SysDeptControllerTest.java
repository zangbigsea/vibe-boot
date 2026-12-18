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
 * 系统部门管理控制器集成测试：
 * 验证 401 未登录拦截、403 越权拦截、400 参数及层级环路校验、树形筛选、祖级路径级联更新与删除保护。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SysDeptControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 验证未登录访问部门树接口返回 401 状态码。
     */
    @Test
    void unauthenticatedAccessShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/system/depts/tree"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));
    }

    /**
     * 验证无部门管理权限的普通业务账号（demo）执行增删改操作返回 403 状态码。
     */
    @Test
    void unauthorizedUserShouldReturn403OnDeptWrite() throws Exception {
        String demoToken = login("demo", "demo123");

        String createBody = """
                {
                  "parentId": 1,
                  "name": "越权新建部门",
                  "orderNo": 10,
                  "status": "ACTIVE"
                }
                """;

        mockMvc.perform(post("/api/system/depts")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        mockMvc.perform(put("/api/system/depts/2")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        mockMvc.perform(delete("/api/system/depts/3")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
    }

    /**
     * 验证非法请求（缺失必填名称、在停用部门下新增、设置自身或子孙为上级）返回 400 状态码。
     */
    @Test
    void invalidDeptRequestsShouldReturn400() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. 部门名称为空
        mockMvc.perform(post("/api/system/depts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 1,
                                  "name": "   ",
                                  "orderNo": 1,
                                  "status": "ACTIVE"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 2. 创建停用状态的测试部门并尝试在其下新建子部门
        MvcResult disabledRes = mockMvc.perform(post("/api/system/depts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 1,
                                  "name": "停用校验测试部",
                                  "orderNo": 88,
                                  "status": "DISABLED"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        long disabledId = objectMapper.readTree(disabledRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/system/depts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "name": "停用下级部门",
                                  "orderNo": 1,
                                  "status": "ACTIVE"
                                }
                                """.formatted(disabledId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 3. 修改时不可将上级部门设为自身
        mockMvc.perform(put("/api/system/depts/" + disabledId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "name": "停用校验测试部",
                                  "orderNo": 88,
                                  "status": "DISABLED"
                                }
                                """.formatted(disabledId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 4. 上级部门不可设为当前部门的子孙部门（1 总部 -> 3 华东分部）
        mockMvc.perform(put("/api/system/depts/1")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 3,
                                  "name": "总部",
                                  "orderNo": 1,
                                  "status": "ACTIVE"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(delete("/api/system/depts/" + disabledId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    /**
     * 验证管理员可见部门/菜单管理菜单，并完成树形筛选、新增、父子级联迁移、删除保护与清理闭环。
     */
    @Test
    void adminShouldCompleteDeptCrudTreeFilterAndCascadeAncestors() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. 验证系统管理目录中已自动包含部门管理与菜单管理菜单
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.menus[?(@.code=='system')].children[*].code",
                        hasItems("system_depts", "system_menus")));

        // 2. 验证按关键字过滤树形结构时保留完整祖先路径（总部 -> 销售部 -> 华东分部）
        mockMvc.perform(get("/api/system/depts/tree")
                        .param("keyword", "华东")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("总部"))
                .andExpect(jsonPath("$.data[0].children[0].name").value("销售部"))
                .andExpect(jsonPath("$.data[0].children[0].children[0].name").value("华东分部"));

        // 3. 创建父部门与子部门，并验证全局时间格式 yyyy-MM-dd HH:mm:ss
        MvcResult parentRes = mockMvc.perform(post("/api/system/depts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 1,
                                  "name": "研发中心",
                                  "orderNo": 10,
                                  "status": "ACTIVE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ancestors").value("0,1"))
                .andExpect(jsonPath("$.data.createdAt").value(matchesPattern("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$")))
                .andReturn();
        long parentId = objectMapper.readTree(parentRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult childRes = mockMvc.perform(post("/api/system/depts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "name": "平台架构组",
                                  "orderNo": 1,
                                  "status": "ACTIVE"
                                }
                                """.formatted(parentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ancestors").value("0,1," + parentId))
                .andReturn();
        long childId = objectMapper.readTree(childRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 4. 将研发中心从总部(1)迁移到销售部(2)，验证自身与子孙祖级路径同步级联刷新
        mockMvc.perform(put("/api/system/depts/" + parentId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 2,
                                  "name": "研发中心",
                                  "orderNo": 12,
                                  "status": "ACTIVE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ancestors").value("0,1,2"));

        mockMvc.perform(get("/api/system/depts")
                        .param("keyword", "平台架构组")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].ancestors").value("0,1,2," + parentId));

        // 5. 含子部门或含用户的部门不可删除（409）
        mockMvc.perform(delete("/api/system/depts/" + parentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900));

        mockMvc.perform(delete("/api/system/depts/3")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900));

        // 6. 先删子部门再删父部门均成功
        mockMvc.perform(delete("/api/system/depts/" + childId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/system/depts/" + parentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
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
