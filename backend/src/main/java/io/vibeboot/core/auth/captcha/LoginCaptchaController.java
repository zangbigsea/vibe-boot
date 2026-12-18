package io.vibeboot.core.auth.captcha;

import cloud.tianai.captcha.application.vo.ImageCaptchaVO;
import cloud.tianai.captcha.validator.common.model.dto.ImageCaptchaTrack;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.Anonymous;
import io.vibeboot.core.common.R;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 登录行为图像验证码控制器：
 * 提供验证码开关查询、随机题型挑战生成与轨迹校验接口（均允许匿名访问）。
 */
@Anonymous
@RestController
@RequestMapping(value = "/api/auth/captcha", name = "登录图像验证码模块")
@RequiredArgsConstructor
@Tag(name = "登录图像验证码", description = "行为验证码开关查询、生成与校验")
public class LoginCaptchaController {

    private final LoginCaptchaService captchaService;

    /**
     * 查询当前系统是否开启登录行为图像验证码。
     *
     * @return 开关配置视图
     */
    @GetMapping(value = "/config", name = "获取登录验证码开关配置")
    @Operation(summary = "获取登录验证码开关配置")
    public R<CaptchaConfigVO> config() {
        return R.ok(new CaptchaConfigVO(captchaService.isEnabled()));
    }

    /**
     * 生成一次随机题型的登录行为图像验证码（禁止浏览器缓存）。
     *
     * @param request  HTTP 请求对象
     * @param response HTTP 响应对象
     * @return 验证码图像数据
     */
    @PostMapping(value = "/generate", name = "生成登录行为图像验证码")
    @Operation(summary = "生成登录行为图像验证码")
    public R<ImageCaptchaVO> generate(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store, no-cache, private");
        response.setHeader("Pragma", "no-cache");
        return R.ok(captchaService.generate(request));
    }

    /**
     * 校验用户行为验证轨迹，通过后签发单次登录授权凭证。
     *
     * @param request HTTP 请求对象
     * @param req     轨迹校验请求体
     * @return 授权凭证视图
     */
    @PostMapping(value = "/verify", name = "校验登录行为图像验证码")
    @Operation(summary = "校验登录行为图像验证码")
    public R<LoginCaptchaService.CaptchaVerifyVO> verify(
            HttpServletRequest request,
            @RequestBody CaptchaVerifyReq req
    ) {
        return R.ok(captchaService.verify(request, req.id(), req.data()));
    }

    /** 验证码开关配置响应 */
    public record CaptchaConfigVO(boolean enabled) {
    }

    /** 验证码轨迹校验请求 */
    public record CaptchaVerifyReq(String id, ImageCaptchaTrack data) {
    }
}
