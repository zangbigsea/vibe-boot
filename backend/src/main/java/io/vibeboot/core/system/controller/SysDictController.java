package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysDictData;
import io.vibeboot.core.system.entity.SysDictType;
import io.vibeboot.core.system.repository.SysDictDataRepository;
import io.vibeboot.core.system.repository.SysDictTypeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 系统数据字典管理控制器，提供字典类型与字典明细项的查询及维护接口（统一返回专用 VO）。
 */
@RestController
@RequestMapping(value = "/api/system/dicts", name = "数据字典管理模块")
@RequiredArgsConstructor
@Tag(name = "数据字典", description = "字典类型与字典明细维护")
public class SysDictController {

    private final SysDictTypeRepository dictTypeRepository;
    private final SysDictDataRepository dictDataRepository;

    /**
     * 查询全部字典类型列表。
     *
     * @return 字典类型视图列表
     */
    @GetMapping(value = "/types", name = "查询字典类型列表")
    @SaCheckPermission("system:dict:list")
    @Operation(summary = "查询字典类型列表")
    public R<List<DictTypeVO>> listTypes() {
        return R.ok(dictTypeRepository.findAllByOrderByIdAsc().stream()
                .map(this::toTypeVO)
                .toList());
    }

    /**
     * 新增字典类型。
     *
     * @param req 字典类型请求参数
     * @return 新增后的字典类型视图
     */
    @PostMapping(value = "/types", name = "新增字典类型")
    @SaCheckPermission("system:dict:create")
    @AuditLog("新增字典类型")
    @Operation(summary = "新增字典类型")
    public R<DictTypeVO> createType(@Valid @RequestBody DictTypeReq req) {
        if (dictTypeRepository.findByCode(req.code().trim()).isPresent()) {
            throw new BizException(ErrorCode.CONFLICT, "字典编码已存在");
        }
        SysDictType type = new SysDictType();
        type.setCode(req.code().trim());
        type.setName(req.name().trim());
        type.setStatus(StringUtils.hasText(req.status()) ? req.status() : "ACTIVE");
        type.setRemark(req.remark());
        return R.ok(toTypeVO(dictTypeRepository.save(type)));
    }

    /**
     * 根据字典编码查询字典明细列表（任何已登录业务用户均可读取用于下拉框回显）。
     *
     * @param dictCode 字典类型编码
     * @return 字典明细视图列表
     */
    @GetMapping(value = "/{dictCode}/items", name = "查询字典明细列表")
    @Operation(summary = "根据编码查询字典明细项")
    public R<List<DictItemVO>> listItems(@PathVariable String dictCode) {
        return R.ok(dictDataRepository.findByDictCodeOrderByOrderNoAscIdAsc(dictCode).stream()
                .map(this::toItemVO)
                .toList());
    }

    /**
     * 在指定字典类型下新增字典明细项。
     *
     * @param dictCode 字典类型编码
     * @param req      字典明细请求参数
     * @return 新增后的字典明细视图
     */
    @PostMapping(value = "/{dictCode}/items", name = "新增字典明细项")
    @SaCheckPermission("system:dict:create")
    @AuditLog("新增字典项")
    @Operation(summary = "新增字典明细项")
    public R<DictItemVO> createItem(@PathVariable String dictCode, @Valid @RequestBody DictItemReq req) {
        dictTypeRepository.findByCode(dictCode)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "字典类型不存在"));
        SysDictData item = new SysDictData();
        item.setDictCode(dictCode);
        item.setLabel(req.label().trim());
        item.setItemValue(req.itemValue().trim());
        item.setTagType(req.tagType());
        item.setOrderNo(req.orderNo() != null ? req.orderNo() : 0);
        item.setStatus(StringUtils.hasText(req.status()) ? req.status() : "ACTIVE");
        return R.ok(toItemVO(dictDataRepository.save(item)));
    }

    /**
     * 更新指定字典明细项。
     *
     * @param id  字典明细 ID
     * @param req 字典明细请求参数
     * @return 更新后的字典明细视图
     */
    @PutMapping(value = "/items/{id}", name = "更新字典明细项")
    @SaCheckPermission("system:dict:update")
    @AuditLog("更新字典项")
    @Operation(summary = "更新字典明细项")
    public R<DictItemVO> updateItem(@PathVariable Long id, @Valid @RequestBody DictItemReq req) {
        SysDictData item = dictDataRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "字典项不存在"));
        item.setLabel(req.label().trim());
        item.setItemValue(req.itemValue().trim());
        item.setTagType(req.tagType());
        item.setOrderNo(req.orderNo() != null ? req.orderNo() : item.getOrderNo());
        if (StringUtils.hasText(req.status())) {
            item.setStatus(req.status());
        }
        return R.ok(toItemVO(dictDataRepository.save(item)));
    }

    /**
     * 逻辑删除指定字典明细项。
     *
     * @param id 字典明细 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/items/{id}", name = "删除字典明细项")
    @SaCheckPermission("system:dict:delete")
    @AuditLog("删除字典项")
    @Operation(summary = "逻辑删除字典明细项")
    public R<Void> deleteItem(@PathVariable Long id) {
        SysDictData item = dictDataRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "字典项不存在"));
        item.setDeleted(true);
        dictDataRepository.save(item);
        return R.ok();
    }

    /**
     * 将字典类型实体转换为视图对象。
     */
    private DictTypeVO toTypeVO(SysDictType t) {
        return new DictTypeVO(t.getId(), t.getCode(), t.getName(), t.getStatus(), t.getRemark());
    }

    /**
     * 将字典明细实体转换为视图对象。
     */
    private DictItemVO toItemVO(SysDictData d) {
        return new DictItemVO(d.getId(), d.getDictCode(), d.getLabel(), d.getItemValue(),
                d.getTagType(), d.getOrderNo(), d.getStatus());
    }

    /** 字典类型保存请求参数 */
    public record DictTypeReq(
            @NotBlank(message = "字典编码不能为空") String code,
            @NotBlank(message = "字典名称不能为空") String name,
            String status,
            String remark
    ) {
    }

    /** 字典明细保存请求参数 */
    public record DictItemReq(
            @NotBlank(message = "标签名不能为空") String label,
            @NotBlank(message = "字典值不能为空") String itemValue,
            String tagType,
            Integer orderNo,
            String status
    ) {
    }

    /** 字典类型视图对象 */
    public record DictTypeVO(Long id, String code, String name, String status, String remark) {
    }

    /** 字典明细视图对象 */
    public record DictItemVO(
            Long id,
            String dictCode,
            String label,
            String itemValue,
            String tagType,
            Integer orderNo,
            String status
    ) {
    }
}
