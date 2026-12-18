package io.vibeboot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

/**
 * VibeBoot 单体应用启动入口。
 */
@SpringBootApplication
@EnableCaching
public class VibeBootApplication {

    /**
     * 应用主入口。
     *
     * @param args 启动命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(VibeBootApplication.class, args);
    }
}
