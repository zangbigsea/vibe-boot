package io.vibeboot.core.auth.captcha;

import cloud.tianai.captcha.application.ImageCaptchaApplication;
import cloud.tianai.captcha.application.TACBuilder;
import cloud.tianai.captcha.application.vo.ImageCaptchaVO;
import cloud.tianai.captcha.common.AnyMap;
import cloud.tianai.captcha.common.response.ApiResponse;
import cloud.tianai.captcha.resource.common.model.dto.Resource;
import cloud.tianai.captcha.validator.common.model.dto.ImageCaptchaTrack;
import cloud.tianai.captcha.validator.impl.SimpleImageCaptchaValidator;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.system.service.SysConfigService;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * 登录行为图像验证码核心服务：
 * 内置耗时校验、轨迹重放拦截、IP 限流与单次授权凭证消费机制，并通过 {@link LoginCaptchaProperties#isEnabled()} 控制总开关。
 */
@Service
public class LoginCaptchaService {

    /**
     * 滑块验证码题型标识
     */
    public static final String SLIDER = "SLIDER";
    /**
     * 旋转验证码题型标识
     */
    public static final String ROTATE = "ROTATE";
    /**
     * 拼接验证码题型标识
     */
    public static final String CONCAT = "CONCAT";
    /**
     * 文字点选验证码题型标识
     */
    public static final String WORD_IMAGE_CLICK = "WORD_IMAGE_CLICK";
    /**
     * 全部支持的题型列表
     */
    private static final List<String> ALL_TYPES = List.of(SLIDER, ROTATE, CONCAT, WORD_IMAGE_CLICK);
    private static final Pattern TOKEN_PATTERN = Pattern.compile("^[a-f0-9]{64}$");

    private final SecureRandom random = new SecureRandom();
    private final LoginCaptchaProperties properties;
    private final SysConfigService sysConfigService;
    private final ImageCaptchaApplication application;
    private final ClasspathCaptchaBackgrounds backgroundProvider;
    private final List<String> activeTypes;

    private final Cache<String, ChallengeMeta> challenges;
    private final Cache<String, GrantMeta> grants;
    private final Cache<String, AtomicInteger> ipMinuteCounter;
    private final Cache<String, AtomicInteger> failureCounter;

    /**
     * 初始化 Tianai Captcha 引擎与单次消费缓存容器（含内置实景底图、文字点选中文字体与分题型容差）。
     *
     * @param properties 验证码配置属性
     */
    public LoginCaptchaService(LoginCaptchaProperties properties, SysConfigService sysConfigService) {
        this.properties = properties;
        this.sysConfigService = sysConfigService;
        this.activeTypes = resolveActiveTypes(properties.getTypes());
        this.backgroundProvider = new ClasspathCaptchaBackgrounds(new ProceduralCaptchaBackgrounds());

        TACBuilder builder = TACBuilder.builder()
                .addDefaultTemplate()
                .setValidator(new SimpleImageCaptchaValidator(0.02F) {
                    @Override
                    public Float recalculateTolerant(Float tolerant, ImageCaptchaTrack track, AnyMap data) {
                        // 文字点选对点击落点容忍度略高（4.5%），其余拖拽题型保持 2%
                        return WORD_IMAGE_CLICK.equals(data.getString("type"))
                                ? Math.min(tolerant, 0.045F)
                                : Math.min(tolerant, 0.02F);
                    }
                })
                .addFont(new Resource("classpath", "META-INF/cut-image/template/fonts/SIMSUN.TTC"))
                .setCacheStore(new CaffeineCaptchaCacheStore())
                .prefix("vibeboot-login-captcha");

        for (String type : ALL_TYPES) {
            builder.addResource(type, new Resource(ClasspathCaptchaBackgrounds.TYPE, "random"))
                    .expire(type, properties.getChallengeTtlSeconds() * 1000L);
        }
        this.application = builder.build();
        this.application.getImageCaptchaResourceManager()
                .registerResourceProvider(this.backgroundProvider);

        this.challenges = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(properties.getChallengeTtlSeconds(), TimeUnit.SECONDS)
                .build();
        this.grants = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(properties.getGrantTtlSeconds(), TimeUnit.SECONDS)
                .build();
        this.ipMinuteCounter = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(60, TimeUnit.SECONDS)
                .build();
        this.failureCounter = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(properties.getFailureWindowSeconds(), TimeUnit.SECONDS)
                .build();
    }

    /**
     * 返回当前是否开启登录行为图像验证码。
     *
     * @return 开启状态
     */
    public boolean isEnabled() {
        if (properties.isRespectSysConfig()) {
            return sysConfigService.getBoolean(SysConfigService.KEY_CAPTCHA_ENABLED, properties.isEnabled());
        }
        return properties.isEnabled();
    }

    /**
     * 返回当前加载的实景验证码底图数量。
     *
     * @return 底图数量
     */
    public int getBackgroundCount() {
        return backgroundProvider.getLoadedCount();
    }

    /**
     * 生成一次随机题型（SLIDER / ROTATE / CONCAT / WORD_IMAGE_CLICK）的行为图像验证码。
     *
     * @param request HTTP 请求对象
     * @return Tianai 验证码图像与挑战 ID
     */
    public ImageCaptchaVO generate(HttpServletRequest request) {
        return generate(request, null);
    }

    /**
     * 生成指定或随机题型的行为图像验证码。
     *
     * @param request    HTTP 请求对象
     * @param forcedType 指定题型（为 null 或空时从已启用题型中随机抽取）
     * @return Tianai 验证码图像与挑战 ID
     */
    public ImageCaptchaVO generate(HttpServletRequest request, String forcedType) {
        if (!isEnabled()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "当前系统已关闭登录图像验证码");
        }
        String clientIp = resolveClientIp(request);
        if (isBlocked(clientIp)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "验证失败次数过多，请稍后再试");
        }
        AtomicInteger count = ipMinuteCounter.get(clientIp, k -> new AtomicInteger(0));
        if (count.incrementAndGet() > properties.getIpGenerateLimit()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "验证码请求过于频繁，请稍后再试");
        }

        String type;
        if (forcedType != null && !forcedType.isBlank()) {
            String normalized = forcedType.trim().toUpperCase(Locale.ROOT);
            if (!ALL_TYPES.contains(normalized)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "不支持的验证码题型: " + forcedType);
            }
            type = normalized;
        } else {
            type = activeTypes.get(random.nextInt(activeTypes.size()));
        }

        ApiResponse<ImageCaptchaVO> response = application.generateCaptcha(type);
        if (!response.isSuccess() || response.getData() == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "生成行为验证码失败");
        }

        ImageCaptchaVO vo = response.getData();
        challenges.put(vo.getId(), new ChallengeMeta(clientIp, System.currentTimeMillis()));
        return vo;
    }

    private List<String> resolveActiveTypes(List<String> configured) {
        if (configured == null || configured.isEmpty()) {
            return ALL_TYPES;
        }
        List<String> valid = configured.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(t -> t.trim().toUpperCase(Locale.ROOT))
                .filter(ALL_TYPES::contains)
                .distinct()
                .toList();
        return valid.isEmpty() ? ALL_TYPES : valid;
    }

    /**
     * 校验用户行为轨迹，通过后签发单次有效的 64 位十六进制登录授权凭证。
     *
     * @param request HTTP 请求对象
     * @param id      挑战 ID
     * @param track   前端采集的滑动/旋转/拼接轨迹
     * @return 校验结果（含挑战 ID 与授权凭证）
     */
    public CaptchaVerifyVO verify(HttpServletRequest request, String id, ImageCaptchaTrack track) {
        if (!isEnabled()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "当前系统已关闭登录图像验证码");
        }
        String clientIp = resolveClientIp(request);
        if (isBlocked(clientIp)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "验证失败次数过多，请稍后再试");
        }
        if (id == null || id.isBlank() || track == null) {
            recordFailure(clientIp);
            throw new BizException(ErrorCode.BAD_REQUEST, "验证码参数不完整");
        }

        ChallengeMeta meta = challenges.asMap().remove(id);
        if (meta == null || !meta.clientIp().equals(clientIp)) {
            recordFailure(clientIp);
            throw new BizException(ErrorCode.BAD_REQUEST, "验证码已过期或失效，请刷新重试");
        }

        long elapsed = System.currentTimeMillis() - meta.issuedAt();
        if (elapsed < properties.getMinSolveMillis()) {
            recordFailure(clientIp);
            throw new BizException(ErrorCode.BAD_REQUEST, "操作过快，请按提示完成拼图验证");
        }

        ApiResponse<?> matchRes = application.matching(id, track);
        if (!matchRes.isSuccess()) {
            recordFailure(clientIp);
            throw new BizException(ErrorCode.BAD_REQUEST, "图像验证未通过，请重试");
        }

        String grantToken = generateGrantToken();
        grants.put(grantToken, new GrantMeta(clientIp));
        return new CaptchaVerifyVO(id, grantToken);
    }

    /**
     * 消费登录授权凭证（单次有效且校验来源 IP 一致）；当开关关闭时自动放行。
     *
     * @param request    HTTP 请求对象
     * @param grantToken 前端提交的授权凭证
     */
    public void consumeGrantToken(HttpServletRequest request, String grantToken) {
        if (!isEnabled()) {
            return;
        }
        if (grantToken == null || !TOKEN_PATTERN.matcher(grantToken).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请先完成图像安全验证");
        }
        GrantMeta grant = grants.asMap().remove(grantToken);
        String clientIp = resolveClientIp(request);
        if (grant == null || !grant.clientIp().equals(clientIp)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "安全验证凭证已失效，请重新完成图像验证");
        }
    }

    /**
     * 应用销毁时释放缓存资源。
     */
    @PreDestroy
    public void destroy() {
        challenges.invalidateAll();
        grants.invalidateAll();
        ipMinuteCounter.invalidateAll();
        failureCounter.invalidateAll();
    }

    private boolean isBlocked(String clientIp) {
        AtomicInteger fails = failureCounter.getIfPresent(clientIp);
        return fails != null && fails.get() >= properties.getFailureLimit();
    }

    private void recordFailure(String clientIp) {
        AtomicInteger fails = failureCounter.get(clientIp, k -> new AtomicInteger(0));
        fails.incrementAndGet();
    }

    private String generateGrantToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private record ChallengeMeta(String clientIp, long issuedAt) {
    }

    private record GrantMeta(String clientIp) {
    }

    /**
     * 行为验证码校验成功返回值
     */
    public record CaptchaVerifyVO(String challengeId, String token) {
    }
}
