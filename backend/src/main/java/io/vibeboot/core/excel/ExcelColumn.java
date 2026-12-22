package io.vibeboot.core.excel;

/**
 * 通用业务 Excel 导入/导出列定义。
 *
 * @param header      表头显示名称
 * @param field       行数据 Map 字段键名
 * @param width       列宽（字符数）
 * @param required    模板导出时是否标记为必填（加 {@code *}）
 * @param sampleValue 导入模板中的示例值（可为空）
 */
public record ExcelColumn(
        String header,
        String field,
        int width,
        boolean required,
        String sampleValue
) {
}
