package io.vibeboot.core.auth.captcha;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * 登录行为图像验证码配置属性，支持通过 {@code vibeboot.auth.captcha.enabled} 开关控制是否启用。
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "vibeboot.auth.captcha")
public class LoginCaptchaProperties {

    /** 是否开启登录图像验证码（默认开启） */
    private boolean enabled = true;

    /** 是否优先读取系统参数表 sys_config 中的 security.captcha.enabled（开发/生产默认 true，测试环境可置 false） */
    private boolean respectSysConfig = true;

    /** 启用的行为验证码题型列表（支持 SLIDER / ROTATE / CONCAT / WORD_IMAGE_CLICK） */
    @NotEmpty
    private List<String> types = List.of("SLIDER", "ROTATE", "CONCAT", "WORD_IMAGE_CLICK");

    /** 验证码挑战有效期（秒） */
    @Min(30)
    @Max(300)
    private long challengeTtlSeconds = 90;

    /** 验证通过后的登录授权凭证有效期（秒） */
    @Min(30)
    @Max(300)
    private long grantTtlSeconds = 90;

    /** 允许的最短人工完成耗时（毫秒），用于拦截自动化脚本瞬时提交 */
    @Min(100)
    @Max(3000)
    private long minSolveMillis = 350;

    /** 单个客户端 IP 每分钟允许生成的验证码次数上限 */
    @Min(1)
    @Max(1000)
    private int ipGenerateLimit = 60;

    /** 连续验证失败触发临时限流的次数阈值 */
    @Min(3)
    @Max(30)
    private int failureLimit = 5;

    /** 失败次数统计时间窗口（秒） */
    @Min(60)
    @Max(3600)
    private int failureWindowSeconds = 300;
}
