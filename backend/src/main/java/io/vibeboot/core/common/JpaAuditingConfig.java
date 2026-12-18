package io.vibeboot.core.common;

import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;

/**
 * JPA 审计自动填充配置，自动将当前登录用户 ID 注入实体 {@code createdBy} 与 {@code updatedBy} 字段。
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {

    /**
     * 提供当前操作人 ID 的审计解析器；非 Web 上下文（如启动初始化）兜底返回 0L。
     *
     * @return AuditorAware 实例
     */
    @Bean
    public AuditorAware<Long> auditorAware() {
        return () -> {
            try {
                if (StpUtil.isLogin()) {
                    return Optional.of(StpUtil.getLoginIdAsLong());
                }
            } catch (Exception ignored) {
                // 非 Web 请求上下文（如系统启动初始化或后台任务）时跳过鉴权读取
            }
            return Optional.of(0L);
        };
    }
}
