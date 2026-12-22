package io.vibeboot.core.file;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 统一安全文件存储配置属性（绑定 {@code vibeboot.file} 前缀）。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "vibeboot.file")
public class FileStorageProperties {

    /**
     * 本地文件存储根目录（支持通过环境变量 {@code VIBEBOOT_FILE_DIR} 覆盖）。
     */
    private String baseDir = "./.data/uploads";

    /**
     * 单文件最大允许大小（单位：字节，默认 10MB）。
     */
    private long maxSizeBytes = 10L * 1024 * 1024;

    /**
     * 允许上传的文件扩展名白名单（全小写，不含点号）。
     */
    private List<String> allowedExtensions = new ArrayList<>(List.of(
            "png", "jpg", "jpeg", "gif", "webp",
            "pdf", "doc", "docx", "xls", "xlsx", "csv", "txt", "zip"
    ));
}
