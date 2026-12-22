package io.vibeboot.core.file;

import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 统一安全文件服务：
 * 执行非空、大小上限、文件名清洗、扩展名白名单与文件头魔数签名五重安全校验，
 * 计算 SHA-256 摘要并使用 UUID 随机路径落盘，防止恶意脚本上传与目录穿越。
 */
@Service
@RequiredArgsConstructor
public class FileService {

    private static final DateTimeFormatter YEAR_MONTH_FMT = DateTimeFormatter.ofPattern("yyyy/MM");
    private static final Map<String, String> SAFE_MIME_MAP = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("csv", "text/csv; charset=UTF-8"),
            Map.entry("txt", "text/plain; charset=UTF-8"),
            Map.entry("zip", "application/zip")
    );

    private final FileStorageProperties properties;
    private final FileStorageProvider storageProvider;
    private final SysFileRepository fileRepository;
    private final CurrentUserService currentUserService;

    /**
     * 安全校验并保存上传文件，返回脱敏元数据视图对象。
     *
     * @param file    上传文件
     * @param bizType 业务分类编码（可选，默认 {@code general}）
     * @param bizId   关联业务记录 ID（可选）
     * @return 文件元数据视图对象
     */
    @Transactional(rollbackFor = Exception.class)
    public FileVO upload(MultipartFile file, String bizType, String bizId) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        long maxBytes = properties.getMaxSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "文件大小超过上限（最大 " + (maxBytes / 1024 / 1024) + "MB）");
        }

        String cleanName = sanitizeOriginalName(file.getOriginalFilename());
        String ext = extractExtension(cleanName);
        if (ext.isEmpty() || !isAllowedExtension(ext)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "不支持的文件类型：" + (ext.isEmpty() ? "未知扩展名" : "." + ext));
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "读取上传文件内容失败");
        }

        validateMagicBytes(ext, content);

        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        String relativePath = LocalDate.now().format(YEAR_MONTH_FMT) + "/" + storedName;
        String sha256 = sha256Hex(content);
        String safeMime = SAFE_MIME_MAP.getOrDefault(ext, "application/octet-stream");

        storageProvider.store(relativePath, new ByteArrayInputStream(content));

        CurrentUser user = currentUserService.getCurrentUser();
        SysFileEntity entity = new SysFileEntity();
        entity.setOriginalName(cleanName);
        entity.setStoredName(storedName);
        entity.setRelativePath(relativePath);
        entity.setExt(ext);
        entity.setContentType(safeMime);
        entity.setSizeBytes((long) content.length);
        entity.setSha256(sha256);
        entity.setBizType(StringUtils.hasText(bizType) ? bizType.trim() : "general");
        entity.setBizId(StringUtils.hasText(bizId) ? bizId.trim() : null);
        entity.setStorageType(storageProvider.storageType());
        entity.setUploaderId(user.userId());
        entity.setUploaderName(user.nickname());
        return toVO(fileRepository.save(entity));
    }

    /**
     * 分页检索文件元数据列表。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @param keyword 原始文件名或上传人模糊关键字
     * @param bizType 业务分类筛选
     * @param ext     扩展名筛选
     * @return 文件分页结果
     */
    @Transactional(readOnly = true)
    public PageResult<FileVO> list(int page, int size, String keyword, String bizType, String ext) {
        Specification<SysFileEntity> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(
                        cb.like(root.get("originalName"), like),
                        cb.like(root.get("uploaderName"), like)
                ));
            }
            if (StringUtils.hasText(bizType)) {
                preds.add(cb.equal(root.get("bizType"), bizType.trim()));
            }
            if (StringUtils.hasText(ext)) {
                preds.add(cb.equal(root.get("ext"), ext.trim().toLowerCase(Locale.ROOT)));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
        Page<SysFileEntity> result = fileRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
        );
        return PageResult.from(result.map(this::toVO));
    }

    /**
     * 加载指定文件的元信息与流式下载资源。
     *
     * @param id 文件元数据主键 ID
     * @return 下载载荷（包含元信息与 Resource）
     */
    @Transactional(readOnly = true)
    public FileDownloadPayload loadForDownload(Long id) {
        SysFileEntity entity = fileRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "文件不存在或已删除"));
        Resource resource = storageProvider.load(entity.getRelativePath());
        return new FileDownloadPayload(entity.getOriginalName(), entity.getContentType(), entity.getSizeBytes(), resource);
    }

    /**
     * 逻辑删除文件元数据并清理对应底层物理文件。
     *
     * @param id 文件元数据主键 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysFileEntity entity = fileRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "文件不存在或已删除"));
        entity.setDeleted(true);
        fileRepository.save(entity);
        storageProvider.delete(entity.getRelativePath());
    }

    /** 清洗原始文件名，剥离路径片段、控制字符与危险字符并限制长度 */
    private String sanitizeOriginalName(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件名不能为空");
        }
        String normalized = raw.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        name = name.replaceAll("[\\r\\n\\t\\x00]", "").trim();
        if (name.isEmpty() || name.contains("..")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法文件名");
        }
        if (name.length() > 200) {
            String ext = extractExtension(name);
            int maxBase = Math.max(1, 200 - (ext.isEmpty() ? 0 : ext.length() + 1));
            name = name.substring(0, maxBase) + (ext.isEmpty() ? "" : "." + ext);
        }
        return name;
    }

    /** 提取全小写文件扩展名（不含点号） */
    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 判断扩展名是否在配置白名单内 */
    private boolean isAllowedExtension(String ext) {
        return properties.getAllowedExtensions().stream()
                .map(s -> s.toLowerCase(Locale.ROOT).trim())
                .anyMatch(ext::equals);
    }

    /** 基于文件头魔数校验真实文件内容，防止伪装扩展名攻击 */
    private void validateMagicBytes(String ext, byte[] bytes) {
        boolean matched = switch (ext) {
            case "png" -> startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "jpg", "jpeg" -> startsWith(bytes, 0xFF, 0xD8, 0xFF);
            case "gif" -> startsWith(bytes, 0x47, 0x49, 0x46, 0x38);
            case "webp" -> bytes.length >= 12
                    && startsWith(bytes, 'R', 'I', 'F', 'F')
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            case "pdf" -> startsWith(bytes, '%', 'P', 'D', 'F');
            case "zip", "docx", "xlsx" -> startsWith(bytes, 0x50, 0x4B, 0x03, 0x04)
                    || startsWith(bytes, 0x50, 0x4B, 0x05, 0x06)
                    || startsWith(bytes, 0x50, 0x4B, 0x07, 0x08);
            case "doc", "xls" -> startsWith(bytes, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1);
            case "txt", "csv" -> containsNoNullByte(bytes);
            default -> false;
        };
        if (!matched) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件内容与扩展名 ." + ext + " 不匹配，已拦截");
        }
    }

    private boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != (prefix[i] & 0xFF)) {
                return false;
            }
        }
        return true;
    }

    private boolean containsNoNullByte(byte[] data) {
        int checkLen = Math.min(data.length, 4096);
        for (int i = 0; i < checkLen; i++) {
            if (data[i] == 0) {
                return false;
            }
        }
        return true;
    }

    private String sha256Hex(byte[] content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(content);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private FileVO toVO(SysFileEntity e) {
        return new FileVO(
                e.getId(),
                e.getOriginalName(),
                e.getExt(),
                e.getContentType(),
                e.getSizeBytes(),
                e.getSha256(),
                e.getBizType(),
                e.getBizId(),
                e.getStorageType(),
                e.getUploaderId(),
                e.getUploaderName(),
                e.getCreatedAt()
        );
    }

    /** 文件元数据对外视图对象 */
    public record FileVO(
            Long id,
            String originalName,
            String ext,
            String contentType,
            Long sizeBytes,
            String sha256,
            String bizType,
            String bizId,
            String storageType,
            Long uploaderId,
            String uploaderName,
            LocalDateTime createdAt
    ) {
    }

    /** 流式下载载荷对象 */
    public record FileDownloadPayload(
            String originalName,
            String contentType,
            Long sizeBytes,
            Resource resource
    ) {
    }
}
