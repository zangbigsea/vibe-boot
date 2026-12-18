package io.vibeboot.guardrails;

import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.DataScopeType;
import io.vibeboot.core.bi.BiRegistry;
import io.vibeboot.core.bi.SafeQueryEngine;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 声明式报表与 BI 配置自动化护栏测试：
 * 启动加载全部数据集 YAML 与看板 JSON 并校验 Schema，同时在 H2 数据库上对每个看板组件执行试查询，
 * 确保不存在字段拼写错误或 SQL 方言不兼容问题。
 */
@SpringBootTest
@ActiveProfiles("test")
class BiSchemaGuardrailTest {

    @Autowired
    private BiRegistry biRegistry;

    @Autowired
    private SafeQueryEngine safeQueryEngine;

    /**
     * 校验所有已注册数据集与看板引用合法，并逐一试跑组件查询。
     */
    @Test
    void allRegisteredBiConfigsShouldPassSchemaAndDryRunOnH2() {
        assertThat(biRegistry.listDatasets()).isNotEmpty();
        assertThat(biRegistry.listDashboards()).isNotEmpty();

        CurrentUser syntheticAdmin = new CurrentUser(
                1L, "admin", "系统管理员", 1L,
                Set.of("SUPER_ADMIN"), Set.of("*"), DataScopeType.ALL, Set.of()
        );

        for (DashboardSpec dashboard : biRegistry.listDashboards()) {
            assertThat(biRegistry.validateWidgetReferences(dashboard)).isEmpty();
            for (DashboardSpec.WidgetSpec widget : dashboard.getWidgets()) {
                DatasetSpec ds = biRegistry.getDataset(widget.getDataset());
                assertThat(ds.getPermission()).isNotBlank();
                Object result = safeQueryEngine.executeWidgetForUser(dashboard, widget, Map.of(), syntheticAdmin);
                assertThat(result).isNotNull();
            }
        }
    }
}
