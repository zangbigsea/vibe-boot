package io.vibeboot.core.excel;

import java.util.List;

/**
 * 通用业务 Excel 批量导入结果视图对象。
 *
 * @param totalRows    读取到的总数据行数
 * @param successCount 成功入库行数
 * @param failureCount 校验失败行数
 * @param errors       行级错误明细列表
 */
public record ExcelImportResult(
        int totalRows,
        int successCount,
        int failureCount,
        List<RowError> errors
) {
    /**
     * 单行导入校验错误明细。
     *
     * @param rowNum  Excel 文件物理行号（从 2 开始，第 1 行为表头）
     * @param message 错误原因中文描述
     */
    public record RowError(int rowNum, String message) {
    }
}
