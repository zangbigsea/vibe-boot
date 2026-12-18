package io.vibeboot.core.bi;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * BI 报表流式 Excel 导出器，基于 Apache POI {@link SXSSFWorkbook} 将表格查询结果导出为 {@code .xlsx} 字节数组。
 */
@Component
public class BiExcelExporter {

    /**
     * 将表格查询结果导出为 Excel (.xlsx) 字节数组。
     *
     * @param sheetTitle 工作表标题
     * @param table      表格查询结果（含列元数据与行数据）
     * @return .xlsx 文件字节数组
     */
    public byte[] export(String sheetTitle, SafeQueryEngine.TableResult table) {
        String safeSheetName = sanitizeSheetName(sheetTitle);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(safeSheetName);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            List<SafeQueryEngine.ColumnMeta> columns = table.columns();
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < columns.size(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(columns.get(c).label());
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(c, 20 * 256);
            }

            List<Map<String, Object>> rows = table.rows();
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                Map<String, Object> rowData = rows.get(r);
                for (int c = 0; c < columns.size(); c++) {
                    Cell cell = row.createCell(c);
                    Object val = rowData.get(columns.get(c).field());
                    writeCellValue(cell, val);
                }
            }

            workbook.write(out);
            workbook.dispose();
            return out.toByteArray();
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "导出 Excel 失败", e.getMessage());
        }
    }

    /**
     * 按值类型写入单元格，数值型保留精度以便 Excel 二次计算。
     */
    private void writeCellValue(Cell cell, Object val) {
        if (val == null) {
            cell.setCellValue("");
        } else if (val instanceof Number num) {
            cell.setCellValue(new BigDecimal(num.toString()).doubleValue());
        } else {
            cell.setCellValue(String.valueOf(val));
        }
    }

    /**
     * 过滤 Excel 工作表名称中的非法字符并限制在 31 个字符以内。
     */
    private String sanitizeSheetName(String title) {
        if (title == null || title.isBlank()) {
            return "报表导出";
        }
        String cleaned = title.replaceAll("[\\\\/?*\\[\\]:]", "_");
        return cleaned.length() > 31 ? cleaned.substring(0, 31) : cleaned;
    }
}
