package io.vibeboot.core.auth.captcha;

import cloud.tianai.captcha.resource.ResourceProvider;
import cloud.tianai.captcha.resource.common.model.dto.Resource;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;

/**
 * 程序化行为验证码背景图提供者：
 * 无需外部图库资源，通过 Java2D 实时绘制 600×360 多层次渐变几何底图供 Tianai 切割拼图/旋转/拼接题型。
 */
public class ProceduralCaptchaBackgrounds implements ResourceProvider {

    /** 资源类型标识 */
    public static final String TYPE = "vibeboot-procedural-background";

    private static final int WIDTH = 600;
    private static final int HEIGHT = 360;

    private static final Color[][] PALETTES = {
            {new Color(15, 32, 65), new Color(30, 96, 175), new Color(56, 189, 248)},
            {new Color(13, 59, 64), new Color(22, 138, 132), new Color(94, 234, 212)},
            {new Color(30, 41, 59), new Color(79, 70, 229), new Color(129, 140, 248)},
            {new Color(20, 48, 72), new Color(14, 116, 144), new Color(103, 232, 249)},
            {new Color(38, 35, 72), new Color(109, 40, 217), new Color(192, 132, 252)}
    };

    private final SecureRandom random = new SecureRandom();

    /**
     * 实时生成一张随机几何纹理 PNG 背景图输入流。
     *
     * @param resource 资源描述符
     * @return PNG 图片字节流
     */
    @Override
    public InputStream getResourceInputStream(Resource resource) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color[] palette = PALETTES[random.nextInt(PALETTES.length)];

            // 1. 绘制对角渐变主底色
            GradientPaint bgPaint = new GradientPaint(
                    0, 0, palette[0],
                    WIDTH, HEIGHT, palette[1]
            );
            g.setPaint(bgPaint);
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 2. 叠加透光几何圆与光斑，增强拼图边缘特征（提升人眼识别与机器防伪度）
            for (int i = 0; i < 12; i++) {
                float alpha = 0.12F + random.nextFloat() * 0.22F;
                Color c = i % 2 == 0 ? palette[2] : Color.WHITE;
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(alpha * 255)));
                int diameter = 50 + random.nextInt(140);
                int x = random.nextInt(WIDTH) - diameter / 3;
                int y = random.nextInt(HEIGHT) - diameter / 3;
                g.fill(new Ellipse2D.Double(x, y, diameter, diameter));
            }

            // 3. 绘制起伏山峦/波浪曲线纹理，避免纯色区域过大导致旋转/拼接题型难以辨识方向
            for (int layer = 0; layer < 3; layer++) {
                Path2D wave = new Path2D.Double();
                double baseY = 140 + layer * 65 + random.nextInt(25);
                wave.moveTo(0, HEIGHT);
                wave.lineTo(0, baseY);
                double freq = 0.008 + random.nextDouble() * 0.012;
                double phase = random.nextDouble() * Math.PI * 2;
                double amp = 22 + random.nextDouble() * 28;
                for (int x = 0; x <= WIDTH; x += 20) {
                    double y = baseY + Math.sin(x * freq + phase) * amp;
                    wave.lineTo(x, y);
                }
                wave.lineTo(WIDTH, HEIGHT);
                wave.closePath();
                int alpha = 35 + layer * 22;
                g.setColor(new Color(palette[2].getRed(), palette[2].getGreen(), palette[2].getBlue(), alpha));
                g.fill(wave);
            }

            // 4. 绘制细微干扰弧线与网格点阵
            g.setStroke(new BasicStroke(1.6F));
            for (int i = 0; i < 10; i++) {
                g.setColor(new Color(255, 255, 255, 40 + random.nextInt(50)));
                g.drawArc(
                        random.nextInt(WIDTH), random.nextInt(HEIGHT),
                        40 + random.nextInt(160), 30 + random.nextInt(120),
                        random.nextInt(360), 70 + random.nextInt(200)
                );
            }
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return new ByteArrayInputStream(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("生成程序化验证码底图失败", e);
        }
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
}
