package io.vibeboot.core.file;

import org.springframework.core.io.Resource;

import java.io.InputStream;

/**
 * 文件底层存储引擎抽象接口，默认提供本地磁盘实现，后续可无侵入扩展 OSS / S3 / MinIO 实现。
 */
public interface FileStorageProvider {

    /**
     * 返回当前存储引擎标识编码（如 {@code LOCAL}、{@code OSS}、{@code S3}）。
     *
     * @return 存储引擎编码
     */
    String storageType();

    /**
     * 将输入流写入指定的相对存储路径。
     *
     * @param relativePath 规范化相对路径（如 {@code 2026/12/uuid.png}）
     * @param inputStream  文件输入流
     */
    void store(String relativePath, InputStream inputStream);

    /**
     * 根据相对存储路径加载可读文件资源。
     *
     * @param relativePath 相对存储路径
     * @return Spring Resource 资源对象
     */
    Resource load(String relativePath);

    /**
     * 删除指定相对存储路径下的物理文件（不存在时静默忽略）。
     *
     * @param relativePath 相对存储路径
     */
    void delete(String relativePath);
}
