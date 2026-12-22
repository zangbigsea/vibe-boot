package io.vibeboot.core.file;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 系统统一安全文件元数据实体，映射物理表 {@code sys_file}。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_file")
@SQLRestriction("deleted = false")
public class SysFileEntity extends BaseEntity {

    /** 清洗后的原始文件名 */
    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    /** 服务端生成的 UUID 存储文件名（唯一） */
    @Column(name = "stored_name", nullable = false, unique = true, length = 128)
    private String storedName;

    /** 相对存储路径（如 {@code 2026/12/uuid.png}） */
    @Column(name = "relative_path", nullable = false, length = 500)
    private String relativePath;

    /** 小写文件扩展名（不含点号） */
    @Column(name = "ext", nullable = false, length = 32)
    private String ext;

    /** 文件 MIME 类型 */
    @Column(name = "content_type", nullable = false, length = 128)
    private String contentType;

    /** 文件字节大小 */
    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    /** 文件内容 SHA-256 哈希摘要 */
    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    /** 业务归属分类编码（如 {@code general}、{@code order}） */
    @Column(name = "biz_type", length = 64)
    private String bizType;

    /** 关联业务记录 ID */
    @Column(name = "biz_id", length = 64)
    private String bizId;

    /** 底层存储引擎编码（如 {@code LOCAL}） */
    @Column(name = "storage_type", nullable = false, length = 32)
    private String storageType;

    /** 上传人用户 ID */
    @Column(name = "uploader_id")
    private Long uploaderId;

    /** 上传人显示名称 */
    @Column(name = "uploader_name", length = 64)
    private String uploaderName;
}
