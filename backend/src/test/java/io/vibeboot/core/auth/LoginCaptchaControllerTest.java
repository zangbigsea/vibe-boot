package io.vibeboot.core.auth;

import cloud.tianai.captcha.application.vo.ImageCaptchaVO;
import io.vibeboot.core.auth.captcha.LoginCaptchaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 登录行为图像验证码集成测试：
 * 显式开启 {@code vibeboot.auth.captcha.enabled=true}，验证开关查询、无凭证登录拦截、随机题型生成与非法轨迹拒绝。
 */
@SpringBootTest(properties = "vibeboot.auth.captcha.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginCaptchaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoginCaptchaService captchaService;

    /**
     * 验证类路径内置了至少 20 张实景行为验证码底图。
     */
    @Test
    void captchaBackgroundPoolShouldContainAtLeastTwentyImages() {
        assertThat(captchaService.getBackgroundCount()).isGreaterThanOrEqualTo(20);
    }

    /**
     * 验证开关配置接口正确返回开启状态。
     */
    @Test
    void configEndpointShouldReportCaptchaEnabled() throws Exception {
        mockMvc.perform(get("/api/auth/captcha/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));
    }

    /**
     * 验证开启图像验证码后，未携带 captchaToken 直接登录会被拒绝。
     */
    @Test
    void loginWithoutCaptchaTokenShouldBeRejectedWhenEnabled() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    /**
     * 验证生成接口能返回随机行为图像验证码挑战数据与图片 Base64。
     */
    @Test
    void generateEndpointShouldReturnBehavioralImageChallenge() throws Exception {
        mockMvc.perform(post("/api/auth/captcha/generate"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.data.id", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.type", in(new String[]{"SLIDER", "ROTATE", "CONCAT", "WORD_IMAGE_CLICK"})))
                .andExpect(jsonPath("$.data.backgroundImage", not(emptyOrNullString())));
    }

    /**
     * 验证文字点选（WORD_IMAGE_CLICK）能正确生成含汉字提示图的挑战数据。
     */
    @Test
    void wordImageClickChallengeShouldRenderTargetTipImage() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.10");
        ImageCaptchaVO vo = captchaService.generate(req, LoginCaptchaService.WORD_IMAGE_CLICK);
        assertThat(vo.getType()).isEqualTo(LoginCaptchaService.WORD_IMAGE_CLICK);
        assertThat(vo.getBackgroundImage()).isNotBlank();
        assertThat(vo.getTemplateImage()).isNotBlank();
    }

    /**
     * 验证提交非法轨迹时接口规范返回 400 业务错误而非服务端异常。
     */
    @Test
    void verifyWithInvalidTrackShouldFailGracefully() throws Exception {
        mockMvc.perform(post("/api/auth/captcha/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"SLIDER_invalid\",\"data\":{\"bgImageWidth\":300,\"bgImageHeight\":180}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }
}
