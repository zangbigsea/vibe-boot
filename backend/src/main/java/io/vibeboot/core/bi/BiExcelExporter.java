package io.vibeboot.core.bi;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * BI 报表导出器：
 * 基于 Apache POI {@link SXSSFWorkbook} 导出标准 Excel（支持 2 级合并分组表头、数字格式、字典中文映射与底部合计行），
 * 同时支持导出带 UTF-8 BOM 的标准 CSV 文件。
 */
@Component
public class BiExcelExporter {

    /**
     * 将看板内嵌表格查询结果导出为 Excel (.xlsx) 字节数组。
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
            CellStyle headerStyle = createHeaderStyle(workbook);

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
                    SafeQueryEngine.ColumnMeta col = columns.get(c);
                    Cell cell = row.createCell(c);
                    Object val = translateDictValue(rowData.get(col.field()), col.dictType(), table.dictLabels());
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
     * 将独立报表查询结果导出为支持多级分组表头、字典翻译与底部合计行的 Excel (.xlsx) 字节数组。
     *
     * @param sheetTitle 工作表标题
     * @param result     报表查询结果
     * @return .xlsx 文件字节数组
     */
    public byte[] exportReportXlsx(String sheetTitle, BiReportQueryService.ReportQueryResult result) {
        String safeSheetName = sanitizeSheetName(sheetTitle);
        List<BiReportQueryService.ReportColumnMeta> columns = result.columns();
        boolean hasGroupHeader = columns.stream()
                .anyMatch(c -> c.groupTitle() != null && !c.groupTitle().isBlank());

        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(safeSheetName);
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle summaryStyle = createSummaryStyle(workbook);

            int dataStartRow;
            if (hasGroupHeader && !columns.isEmpty()) {
                Row topRow = sheet.createRow(0);
                Row subRow = sheet.createRow(1);
                for (int c = 0; c < columns.size(); c++) {
                    BiReportQueryService.ReportColumnMeta col = columns.get(c);
                    Cell topCell = topRow.createCell(c);
                    Cell subCell = subRow.createCell(c);
                    topCell.setCellStyle(headerStyle);
                    subCell.setCellStyle(headerStyle);
                    if (col.groupTitle() != null && !col.groupTitle().isBlank()) {
                        topCell.setCellValue(col.groupTitle());
                        subCell.setCellValue(col.label());
                    } else {
                        topCell.setCellValue(col.label());
                    }
                    sheet.setColumnWidth(c, 18 * 256);
                }

                // 合并相邻同 groupTitle 的一级表头；无分组列纵向合并两行
                int c = 0;
                while (c < columns.size()) {
                    String g = columns.get(c).groupTitle();
                    if (g == null || g.isBlank()) {
                        sheet.addMergedRegion(new CellRangeAddress(0, 1, c, c));
                        c++;
                    } else {
                        int end = c;
                        while (end + 1 < columns.size() && Objects.equals(g, columns.get(end + 1).groupTitle())) {
                            end++;
                        }
                        if (end > c) {
                            sheet.addMergedRegion(new CellRangeAddress(0, 0, c, end));
                        }
                        c = end + 1;
                    }
                }
                dataStartRow = 2;
            } else {
                Row headerRow = sheet.createRow(0);
                for (int c = 0; c < columns.size(); c++) {
                    Cell cell = headerRow.createCell(c);
                    cell.setCellValue(columns.get(c).label());
                    cell.setCellStyle(headerStyle);
                    sheet.setColumnWidth(c, 18 * 256);
                }
                dataStartRow = 1;
            }

            List<Map<String, Object>> rows = result.rows();
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(dataStartRow + r);
                Map<String, Object> rowData = rows.get(r);
                for (int c = 0; c < columns.size(); c++) {
                    BiReportQueryService.ReportColumnMeta col = columns.get(c);
                    Cell cell = row.createCell(c);
                    Object rawVal = rowData.get(col.field());
                    writeReportCellValue(cell, rawVal, col, result.dictLabels());
                }
            }

            if (result.summaryRow() != null && !result.summaryRow().isEmpty()) {
                Row sumRow = sheet.createRow(dataStartRow + rows.size());
                for (int c = 0; c < columns.size(); c++) {
                    BiReportQueryService.ReportColumnMeta col = columns.get(c);
                    Cell cell = sumRow.createCell(c);
                    cell.setCellStyle(summaryStyle);
                    Object rawVal = result.summaryRow().get(col.field());
                    writeReportCellValue(cell, rawVal, col, result.dictLabels());
                }
            }

            workbook.write(out);
            workbook.dispose();
            return out.toByteArray();
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "导出报表 Excel 失败", e.getMessage());
        }
    }

    /**
     * 将独立报表查询结果导出为带 UTF-8 BOM 的 CSV 字节数组。
     *
     * @param result 报表查询结果
     * @return CSV 字节数组
     */
    public byte[] exportReportCsv(BiReportQueryService.ReportQueryResult result) {
        StringBuilder sb = new StringBuilder();
        List<BiReportQueryService.ReportColumnMeta> columns = result.columns();

        for (int c = 0; c < columns.size(); c++) {
            if (c > 0) {
                sb.append(',');
            }
            BiReportQueryService.ReportColumnMeta col = columns.get(c);
            String title = col.groupTitle() != null && !col.groupTitle().isBlank()
                    ? col.groupTitle() + " - " + col.label()
                    : col.label();
            sb.append(escapeCsv(title));
        }
        sb.append("\r\n");

        for (Map<String, Object> row : result.rows()) {
            appendCsvRow(sb, columns, row, result.dictLabels());
        }
        if (result.summaryRow() != null && !result.summaryRow().isEmpty()) {
            appendCsvRow(sb, columns, result.summaryRow(), result.dictLabels());
        }

        byte[] bom = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = sb.toString().getBytes(StandardCharsets.UTF_8);
        byte[] all = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, all, 0, bom.length);
        System.arraycopy(body, 0, all, bom.length, body.length);
        return all;
    }

    private void appendCsvRow(
            StringBuilder sb,
            List<BiReportQueryService.ReportColumnMeta> columns,
            Map<String, Object> row,
            Map<String, Map<String, String>> dictLabels
    ) {
        for (int c = 0; c < columns.size(); c++) {
            if (c > 0) {
                sb.append(',');
            }
            BiReportQueryService.ReportColumnMeta col = columns.get(c);
            Object val = translateDictValue(row.get(col.field()), col.dictType(), dictLabels);
            if (val != null && "percent".equals(col.format()) && val instanceof Number num) {
                BigDecimal pct = new BigDecimal(num.toString()).multiply(BigDecimal.valueOf(100));
                sb.append(escapeCsv(pct.setScale(2, java.math.RoundingMode.HALF_UP) + "%"));
            } else {
                sb.append(escapeCsv(val != null ? String.valueOf(val) : ""));
            }
        }
        sb.append("\r\n");
    }

    private void writeReportCellValue(
            Cell cell,
            Object rawVal,
            BiReportQueryService.ReportColumnMeta col,
            Map<String, Map<String, String>> dictLabels
    ) {
        Object val = translateDictValue(rawVal, col.dictType(), dictLabels);
        if (val != null && "percent".equals(col.format()) && val instanceof Number num) {
            BigDecimal pct = new BigDecimal(num.toString()).multiply(BigDecimal.valueOf(100));
            cell.setCellValue(pct.setScale(2, java.math.RoundingMode.HALF_UP) + "%");
            return;
        }
        writeCellValue(cell, val);
    }

    private Object translateDictValue(
            Object rawVal,
            String dictType,
            Map<String, Map<String, String>> dictLabels
    ) {
        if (rawVal == null || dictType == null || dictType.isBlank() || dictLabels == null) {
            return rawVal;
        }
        Map<String, String> dict = dictLabels.get(dictType);
        if (dict == null) {
            return rawVal;
        }
        return dict.getOrDefault(String.valueOf(rawVal), String.valueOf(rawVal));
    }

    private CellStyle createHeaderStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle createSummaryStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.LEMON_CHIFFON.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private String escapeCsv(String text) {
        if (text == null) {
            return "";
        }
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private void writeCellValue(Cell cell, Object val) {
        if (val == null) {
            cell.setCellValue("");
        } else if (val instanceof Number num) {
            cell.setCellValue(new BigDecimal(num.toString()).doubleValue());
        } else {
            cell.setCellValue(String.valueOf(val));
        }
    }

    private String sanitizeSheetName(String title) {
        if (title == null || title.isBlank()) {
            return "报表导出";
        }
        String cleaned = title.replaceAll("[\\\\/?*\\[\\]:]", "_");
        return cleaned.length() > 31 ? cleaned.substring(0, 31) : cleaned;
    }
}
