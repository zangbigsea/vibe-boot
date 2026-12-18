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
 * 系统菜单权限管理控制器集成测试：
 * 验证 401/403/400 校验、防环与保护节点拦截、树形筛选、CRUD 闭环、角色关联清理及删除后同编码重建。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SysMenuControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 验证未登录请求访问菜单树接口返回 401 状态码。
     */
    @Test
    void unauthenticatedAccessShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/system/menus/tree"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));
    }

    /**
     * 验证无菜单权限的业务员账号（demo）查询及写操作均返回 403 状态码。
     */
    @Test
    void unauthorizedUserShouldReturn403OnMenuEndpoints() throws Exception {
        String demoToken = login("demo", "demo123");

        mockMvc.perform(get("/api/system/menus/tree")
                        .header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + demoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 0,
                                  "code": "unauth_menu",
                                  "title": "越权菜单",
                                  "type": "MENU",
                                  "routePath": "/unauth",
                                  "orderNo": 1,
                                  "visible": true
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
    }

    /**
     * 验证非法入参、类型必填约束、按钮下挂子节点、环状父级及内置核心菜单删除保护均返回 400。
     */
    @Test
    void invalidMenuOperationsShouldReturn400() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. BUTTON 未填写 permCode
        mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 2,
                                  "code": "bad_btn",
                                  "title": "缺权限按钮",
                                  "type": "BUTTON",
                                  "orderNo": 1
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 2. MENU 未填写 routePath
        mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 0,
                                  "code": "bad_menu",
                                  "title": "缺路由菜单",
                                  "type": "MENU",
                                  "orderNo": 1
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 3. 尝试在按钮节点（system_user_create）下挂接子菜单
        Long buttonNodeId = findMenuIdByCode(adminToken, "system_user_create");
        mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "code": "under_button",
                                  "title": "按钮下子菜单",
                                  "type": "MENU",
                                  "routePath": "/under-button",
                                  "orderNo": 1
                                }
                                """.formatted(buttonNodeId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 4. 尝试将 system 目录的上级设为自身子节点 system_menus（环状拦截）
        Long systemDirId = findMenuIdByCode(adminToken, "system");
        Long systemMenusId = findMenuIdByCode(adminToken, "system_menus");
        mockMvc.perform(put("/api/system/menus/" + systemDirId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "code": "system",
                                  "title": "系统管理",
                                  "type": "DIR",
                                  "routePath": "/system",
                                  "icon": "Setting",
                                  "orderNo": 90,
                                  "visible": true
                                }
                                """.formatted(systemMenusId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 5. 含有子节点的目录不可变更为 BUTTON 类型
        mockMvc.perform(put("/api/system/menus/" + systemDirId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 0,
                                  "code": "system",
                                  "title": "系统管理",
                                  "type": "BUTTON",
                                  "permCode": "system:dir:btn",
                                  "orderNo": 90
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 6. 受保护的核心内置菜单（home / system_menus）不可删除
        Long homeId = findMenuIdByCode(adminToken, "home");
        mockMvc.perform(delete("/api/system/menus/" + homeId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(delete("/api/system/menus/" + systemMenusId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    /**
     * 验证管理员完成 目录 -> 菜单 -> 按钮 树形维护闭环、删除保护、角色绑定安全清理及删除后同编码重建。
     */
    @Test
    void adminShouldCompleteMenuCrudCleanupAndReuseDeletedCode() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. 创建目录
        MvcResult dirRes = mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 0,
                                  "code": "test_ops_dir",
                                  "title": "运维中心",
                                  "type": "DIR",
                                  "routePath": "/ops",
                                  "icon": "Monitor",
                                  "orderNo": 80,
                                  "visible": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdAt").value(matchesPattern("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$")))
                .andReturn();
        long dirId = objectMapper.readTree(dirRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. 创建子菜单
        MvcResult menuRes = mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "code": "test_ops_tasks",
                                  "title": "任务调度",
                                  "type": "MENU",
                                  "routePath": "/ops/tasks",
                                  "component": "modules/ops/TaskView",
                                  "icon": "Calendar",
                                  "permCode": "ops:task:list",
                                  "orderNo": 1,
                                  "visible": true
                                }
                                """.formatted(dirId)))
                .andExpect(status().isOk())
                .andReturn();
        long menuId = objectMapper.readTree(menuRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 3. 创建子按钮
        MvcResult btnRes = mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "code": "test_ops_task_run",
                                  "title": "触发任务",
                                  "type": "BUTTON",
                                  "permCode": "ops:task:run",
                                  "orderNo": 1
                                }
                                """.formatted(menuId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.visible").value(false))
                .andReturn();
        long btnId = objectMapper.readTree(btnRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 4. 按按钮关键字过滤菜单树，验证祖先链（运维中心 -> 任务调度 -> 触发任务）完整保留
        mockMvc.perform(get("/api/system/menus/tree")
                        .param("keyword", "ops:task:run")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("test_ops_dir"))
                .andExpect(jsonPath("$.data[0].children[0].code").value("test_ops_tasks"))
                .andExpect(jsonPath("$.data[0].children[0].children[0].code").value("test_ops_task_run"));

        // 5. 更新菜单标题与排序
        mockMvc.perform(put("/api/system/menus/" + menuId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": %d,
                                  "code": "test_ops_tasks",
                                  "title": "定时任务调度",
                                  "type": "MENU",
                                  "routePath": "/ops/tasks",
                                  "component": "modules/ops/TaskView",
                                  "icon": "Calendar",
                                  "permCode": "ops:task:list",
                                  "orderNo": 5,
                                  "visible": true
                                }
                                """.formatted(dirId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("定时任务调度"));

        // 6. 存在子节点时删除父菜单返回 409
        mockMvc.perform(delete("/api/system/menus/" + menuId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900));

        // 7. 依次删除 按钮 -> 菜单 -> 目录，并立即验证 /api/auth/me 与 /api/system/roles 无关联残余异常
        mockMvc.perform(delete("/api/system/menus/" + btnId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/system/menus/" + menuId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/system/menus/" + dirId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/system/roles")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 8. 软删除后支持使用同一编码重建，并清理重建记录
        MvcResult recreated = mockMvc.perform(post("/api/system/menus")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 0,
                                  "code": "test_ops_dir",
                                  "title": "重建运维中心",
                                  "type": "DIR",
                                  "routePath": "/ops",
                                  "icon": "Monitor",
                                  "orderNo": 80,
                                  "visible": true
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        long recreatedId = objectMapper.readTree(recreated.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mockMvc.perform(delete("/api/system/menus/" + recreatedId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    /**
     * 通过平铺列表接口查找指定唯一编码对应的菜单主键 ID。
     *
     * @param token 登录令牌
     * @param code  菜单唯一编码
     * @return 菜单主键 ID
     */
    private Long findMenuIdByCode(String token, String code) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/system/menus")
                        .param("keyword", code)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        for (JsonNode item : data) {
            if (code.equals(item.path("code").asText())) {
                return item.path("id").asLong();
            }
        }
        throw new IllegalStateException("未找到测试菜单编码: " + code);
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
