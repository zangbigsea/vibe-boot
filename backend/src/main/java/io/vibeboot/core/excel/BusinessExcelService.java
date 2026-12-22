package io.vibeboot.core.excel;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 通用业务 Excel 导入与流式导出服务：
 * - 模板导出：生成统一浅蓝表头、必填星号标识与示例数据行；
 * - 业务导出：基于 SXSSFWorkbook 流式写入（默认上限 50,000 行），内置公式注入转义防护；
 * - 批量导入：校验 {@code .xlsx} 后缀与 ZIP 魔数，按表头映射解析为行 Map 并保留物理行号。
 */
@Service
public class BusinessExcelService {

    public static final int DEFAULT_MAX_IMPORT_ROWS = 5_000;
    public static final int DEFAULT_MAX_EXPORT_ROWS = 50_000;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    /**
     * 导出带必填星号表头与样例行的 Excel 导入模板。
     *
     * @param fileName  下载文件名（不含或含 .xlsx 均可）
     * @param sheetName 工作表名称
     * @param columns   列定义列表
     * @return 标准 Excel 文件下载响应
     */
    public ResponseEntity<byte[]> exportTemplate(String fileName, String sheetName, List<ExcelColumn> columns) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(sheetName);
            CellStyle headerStyle = createHeaderStyle(wb);

            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(24);
            Row sampleRow = sheet.createRow(1);

            for (int i = 0; i < columns.size(); i++) {
                ExcelColumn col = columns.get(i);
                Cell headerCell = headerRow.createCell(i);
                headerCell.setCellValue(col.required() ? col.header() + " *" : col.header());
                headerCell.setCellStyle(headerStyle);

                Cell sampleCell = sampleRow.createCell(i);
                sampleCell.setCellValue(col.sampleValue() != null ? col.sampleValue() : "");
                sheet.setColumnWidth(i, Math.max(12, col.width()) * 256);
            }

            wb.write(out);
            return buildXlsxResponse(fileName, out.toByteArray());
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "生成 Excel 导入模板失败");
        }
    }

    /**
     * 流式导出业务列表数据为 {@code .xlsx} 文件（防 OOM 与公式注入）。
     *
     * @param fileName  下载文件名
     * @param sheetName 工作表名称
     * @param columns   列定义列表
     * @param rows      行数据集合
     * @return 标准 Excel 文件下载响应
     */
    public ResponseEntity<byte[]> exportRows(
            String fileName,
            String sheetName,
            List<ExcelColumn> columns,
            List<Map<String, Object>> rows
    ) {
        if (rows.size() > DEFAULT_MAX_EXPORT_ROWS) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "单次导出行数超过上限（最大 " + DEFAULT_MAX_EXPORT_ROWS + " 行），请缩小筛选范围");
        }

        try (SXSSFWorkbook wb = new SXSSFWorkbook(200); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(sheetName);
            CellStyle headerStyle = createHeaderStyle(wb);

            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(24);
            for (int i = 0; i < columns.size(); i++) {
                ExcelColumn col = columns.get(i);
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(col.header());
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, Math.max(12, col.width()) * 256);
            }

            for (int r = 0; r < rows.size(); r++) {
                Row dataRow = sheet.createRow(r + 1);
                Map<String, Object> rowMap = rows.get(r);
                for (int c = 0; c < columns.size(); c++) {
                    Cell cell = dataRow.createCell(c);
                    Object val = rowMap.get(columns.get(c).field());
                    writeSafeCellValue(cell, val);
                }
            }

            wb.write(out);
            wb.dispose();
            return buildXlsxResponse(fileName, out.toByteArray());
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "导出 Excel 文件失败");
        }
    }

    /**
     * 安全读取上传的 {@code .xlsx} 文件并返回按清洗表头映射的行列表。
     *
     * @param file    上传的 Excel 文件
     * @param maxRows 允许解析的最大数据行数
     * @return 解析后的行数据列表
     */
    public List<ParsedExcelRow> readRows(MultipartFile file, int maxRows) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请上传有效的 .xlsx 文件");
        }
        String original = file.getOriginalFilename();
        if (original == null || !original.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持上传 .xlsx 格式的 Excel 文件");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "读取 Excel 文件失败");
        }
        if (bytes.length < 4 || (bytes[0] & 0xFF) != 0x50 || (bytes[1] & 0xFF) != 0x4B) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件内容不是合法的 .xlsx 工作簿");
        }

        DataFormatter formatter = new DataFormatter();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            if (wb.getNumberOfSheets() == 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Excel 文件不包含任何工作表");
            }
            Sheet sheet = wb.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Excel 第 1 行表头不能为空");
            }

            Map<Integer, String> colHeaders = new LinkedHashMap<>();
            for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                String rawHeader = formatter.formatCellValue(headerRow.getCell(c));
                String cleanHeader = normalizeHeader(rawHeader);
                if (!cleanHeader.isEmpty()) {
                    colHeaders.put(c, cleanHeader);
                }
            }
            if (colHeaders.isEmpty()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Excel 表头列不能为空");
            }

            List<ParsedExcelRow> rows = new ArrayList<>();
            int lastRow = sheet.getLastRowNum();
            for (int r = 1; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<>();
                boolean hasAnyText = false;
                for (Map.Entry<Integer, String> entry : colHeaders.entrySet()) {
                    String val = readCellAsString(row.getCell(entry.getKey()), formatter);
                    values.put(entry.getValue(), val);
                    if (!val.isEmpty()) {
                        hasAnyText = true;
                    }
                }
                if (!hasAnyText) {
                    continue;
                }
                if (rows.size() >= maxRows) {
                    throw new BizException(ErrorCode.BAD_REQUEST,
                            "单次导入行数超过上限（最大 " + maxRows + " 行）");
                }
                rows.add(new ParsedExcelRow(r + 1, values));
            }
            return rows;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Excel 文件解析失败，请确认使用标准模板");
        }
    }

    private String normalizeHeader(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("*", "").replace("＊", "").trim();
    }

    private String readCellAsString(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            LocalDateTime dt = cell.getLocalDateTimeCellValue();
            if (dt.toLocalTime().getHour() == 0 && dt.toLocalTime().getMinute() == 0 && dt.toLocalTime().getSecond() == 0) {
                return dt.toLocalDate().format(DATE_FMT);
            }
            return dt.format(DATETIME_FMT);
        }
        return formatter.formatCellValue(cell).trim();
    }

    private void writeSafeCellValue(Cell cell, Object val) {
        if (val == null) {
            cell.setCellValue("");
            return;
        }
        if (val instanceof BigDecimal bd) {
            cell.setCellValue(bd.doubleValue());
            return;
        }
        if (val instanceof Number num) {
            cell.setCellValue(num.doubleValue());
            return;
        }
        if (val instanceof LocalDate date) {
            cell.setCellValue(date.format(DATE_FMT));
            return;
        }
        if (val instanceof LocalDateTime dt) {
            cell.setCellValue(dt.format(DATETIME_FMT));
            return;
        }
        String text = String.valueOf(val);
        // 防护 Excel 公式注入：文本首字符为 = + - @ 时前缀单引号
        if (!text.isEmpty() && "=+-@".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        cell.setCellValue(text);
    }

    private CellStyle createHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        style.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private ResponseEntity<byte[]> buildXlsxResponse(String fileName, byte[] data) {
        String normalized = fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx") ? fileName : fileName + ".xlsx";
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(normalized, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .contentLength(data.length)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(data);
    }

    /**
     * 单行解析后的 Excel 数据记录。
     *
     * @param rowNum 物理行号（从 2 开始）
     * @param values 表头 -> 单元格文本映射
     */
    public record ParsedExcelRow(int rowNum, Map<String, String> values) {
    }
}
