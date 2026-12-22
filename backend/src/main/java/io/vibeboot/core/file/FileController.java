package io.vibeboot.core.file;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * 统一安全文件管理控制器：
 * 提供文件安全上传、分页检索、流式附件下载与逻辑删除接口。
 */
@RestController
@RequestMapping(value = "/api/system/files", name = "文件存储管理模块")
@RequiredArgsConstructor
@Tag(name = "文件管理", description = "统一安全文件上传、检索、下载与删除")
public class FileController {

    private final FileService fileService;

    /**
     * 安全上传文件（任意已登录用户均可调用，内置五重安全校验）。
     *
     * @param file    上传文件对象
     * @param bizType 业务分类编码（可选，默认 {@code general}）
     * @param bizId   关联业务记录 ID（可选）
     * @return 文件元数据视图对象
     */
    @PostMapping(value = "/upload", name = "上传文件", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog("上传文件")
    @Operation(summary = "安全上传文件")
    public R<FileService.FileVO> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String bizId
    ) {
        return R.ok(fileService.upload(file, bizType, bizId));
    }

    /**
     * 分页查询已上传文件元数据列表。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @param keyword 文件名或上传人关键字
     * @param bizType 业务分类筛选
     * @param ext     扩展名筛选
     * @return 文件分页结果
     */
    @GetMapping(name = "分页查询文件列表")
    @SaCheckPermission("system:file:list")
    @Operation(summary = "分页查询文件列表")
    public R<PageResult<FileService.FileVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String ext
    ) {
        return R.ok(fileService.list(page, size, keyword, bizType, ext));
    }

    /**
     * 流式下载指定文件（强制 {@code attachment} 与 {@code nosniff} 响应头）。
     *
     * @param id 文件元数据主键 ID
     * @return 流式文件下载响应
     */
    @GetMapping(value = "/{id}/download", name = "下载文件")
    @Operation(summary = "安全流式下载文件")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        FileService.FileDownloadPayload payload = fileService.loadForDownload(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(payload.originalName(), StandardCharsets.UTF_8)
                .build();
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(payload.contentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(payload.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(payload.resource());
    }

    /**
     * 逻辑删除指定文件并清理底层存储文件。
     *
     * @param id 文件元数据主键 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除文件")
    @SaCheckPermission("system:file:delete")
    @AuditLog("删除文件")
    @Operation(summary = "删除文件")
    public R<Void> delete(@PathVariable Long id) {
        fileService.delete(id);
        return R.ok();
    }
}
