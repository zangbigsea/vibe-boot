package io.vibeboot.core.file;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * 默认本地磁盘文件存储实现：
 * 对所有读写删路径执行规范化校验，严防 {@code ../} 目录穿越攻击。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalFileStorageProvider implements FileStorageProvider {

    private final FileStorageProperties properties;

    /**
     * 返回存储类型标识 {@code LOCAL}。
     *
     * @return 存储类型编码
     */
    @Override
    public String storageType() {
        return "LOCAL";
    }

    /**
     * 将文件流安全写入本地存储目录。
     *
     * @param relativePath 相对存储路径
     * @param inputStream  文件字节流
     */
    @Override
    public void store(String relativePath, InputStream inputStream) {
        Path target = resolveSafePath(relativePath);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.error("本地文件写入失败: {}", target, e);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "文件保存失败，请稍后重试");
        }
    }

    /**
     * 加载本地磁盘文件为流式下载资源。
     *
     * @param relativePath 相对存储路径
     * @return 文件资源对象
     */
    @Override
    public Resource load(String relativePath) {
        Path target = resolveSafePath(relativePath);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new BizException(ErrorCode.NOT_FOUND, "物理文件不存在或已被清理");
        }
        try {
            return new UrlResource(target.toUri());
        } catch (MalformedURLException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "文件读取异常");
        }
    }

    /**
     * 删除指定物理文件（文件不存在时忽略）。
     *
     * @param relativePath 相对存储路径
     */
    @Override
    public void delete(String relativePath) {
        Path target = resolveSafePath(relativePath);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("物理文件删除失败: {}", target, e);
        }
    }

    /**
     * 解析并校验目标路径必须位于配置的根目录内，阻止路径穿越。
     *
     * @param relativePath 相对路径
     * @return 安全的绝对路径
     */
    private Path resolveSafePath(String relativePath) {
        if (relativePath == null || relativePath.isBlank() || relativePath.contains("\0")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法文件路径");
        }
        Path root = Paths.get(properties.getBaseDir()).toAbsolutePath().normalize();
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法文件路径：禁止越界访问");
        }
        return resolved;
    }
}
