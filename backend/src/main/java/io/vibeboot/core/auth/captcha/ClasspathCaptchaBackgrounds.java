package io.vibeboot.core.auth.captcha;

import cloud.tianai.captcha.resource.ResourceProvider;
import cloud.tianai.captcha.resource.common.model.dto.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 类路径实景行为验证码底图提供者：
 * 启动时从 {@code classpath:captcha/bg/} 预加载实景风景底图（600×360）至内存随机分发，
 * 若未找到静态图片资源则自动降级至 {@link ProceduralCaptchaBackgrounds} 程序化底图。
 */
public class ClasspathCaptchaBackgrounds implements ResourceProvider {

    private static final Logger log = LoggerFactory.getLogger(ClasspathCaptchaBackgrounds.class);

    /** 资源类型标识 */
    public static final String TYPE = "vibeboot-classpath-background";

    private static final String[] PATTERNS = {
            "classpath*:captcha/bg/*.jpg",
            "classpath*:captcha/bg/*.jpeg",
            "classpath*:captcha/bg/*.png"
    };

    private final SecureRandom random = new SecureRandom();
    private final List<byte[]> images;
    private final ProceduralCaptchaBackgrounds fallback;

    /**
     * 扫描并预加载类路径下的验证码实景底图。
     *
     * @param fallback 当静态底图目录为空时使用的程序化兜底提供者
     */
    public ClasspathCaptchaBackgrounds(ProceduralCaptchaBackgrounds fallback) {
        this.fallback = fallback;
        this.images = loadClasspathImages();
        if (this.images.isEmpty()) {
            log.warn("未在 classpath:captcha/bg/ 检测到验证码实景底图，将降级使用程序化渐变底图");
        } else {
            log.info("已加载 {} 张行为验证码实景底图", this.images.size());
        }
    }

    /**
     * 返回已成功加载到内存的静态底图数量。
     *
     * @return 底图数量
     */
    public int getLoadedCount() {
        return images.size();
    }

    /**
     * 随机选取一张实景底图并返回只读字节输入流；底图为空时回退至程序化绘制。
     *
     * @param resource 资源描述符
     * @return 图片字节输入流
     */
    @Override
    public InputStream getResourceInputStream(Resource resource) {
        if (images.isEmpty()) {
            return fallback.getResourceInputStream(resource);
        }
        byte[] selected = images.get(random.nextInt(images.size()));
        return new ByteArrayInputStream(selected);
    }

    /**
     * 判断是否支持该资源类型。
     *
     * @param resource 资源描述符
     * @return 是否支持
     */
    @Override
    public boolean supported(Resource resource) {
        return TYPE.equals(resource.getType());
    }

    /**
     * 返回提供者名称。
     *
     * @return 提供者名称
     */
    @Override
    public String getName() {
        return TYPE;
    }

    private List<byte[]> loadClasspathImages() {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        List<org.springframework.core.io.Resource> matched = new ArrayList<>();
        for (String pattern : PATTERNS) {
            try {
                org.springframework.core.io.Resource[] found = resolver.getResources(pattern);
                matched.addAll(Arrays.asList(found));
            } catch (IOException ex) {
                log.warn("扫描验证码底图路径 {} 失败: {}", pattern, ex.getMessage());
            }
        }
        matched.sort(Comparator.comparing(
                r -> r.getFilename() == null ? "" : r.getFilename(),
                String::compareToIgnoreCase
        ));

        List<byte[]> loaded = new ArrayList<>(matched.size());
        for (org.springframework.core.io.Resource res : matched) {
            if (!res.isReadable()) {
                continue;
            }
            try (InputStream in = res.getInputStream()) {
                byte[] bytes = in.readAllBytes();
                if (bytes.length > 0) {
                    loaded.add(bytes);
                }
            } catch (IOException ex) {
                log.warn("读取验证码底图 {} 失败: {}", res.getFilename(), ex.getMessage());
            }
        }
        return List.copyOf(loaded);
    }
}
