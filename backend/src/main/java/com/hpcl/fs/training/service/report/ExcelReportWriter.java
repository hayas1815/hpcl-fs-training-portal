package com.hpcl.fs.training.service.report;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/** Writes a ReportTable as a formatted .xlsx workbook. */
@Component
public class ExcelReportWriter {

    public byte[] write(ReportTable table) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = wb.createSheet(safeSheetName(table.getSheetName()));
            int cols = Math.max(1, table.getColumnCount());

            XSSFColor navy = new XSSFColor(new byte[]{11, 79, (byte) 156}, null);
            XSSFColor dark = new XSSFColor(new byte[]{15, 23, 42}, null);
            XSSFColor grey = new XSSFColor(new byte[]{100, 116, (byte) 139}, null);
            XSSFColor light = new XSSFColor(new byte[]{(byte) 241, (byte) 245, (byte) 249}, null);
            XSSFColor band = new XSSFColor(new byte[]{(byte) 248, (byte) 250, (byte) 252}, null);
            XSSFColor borderColor = new XSSFColor(new byte[]{(byte) 203, (byte) 213, (byte) 225}, null);
            XSSFColor white = new XSSFColor(new byte[]{(byte) 255, (byte) 255, (byte) 255}, null);

            XSSFCellStyle titleStyle = wb.createCellStyle();
            XSSFFont titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 15);
            titleFont.setColor(navy);
            titleFont.setFontName("Calibri");
            titleStyle.setFont(titleFont);
            titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            XSSFCellStyle subtitleStyle = wb.createCellStyle();
            XSSFFont subtitleFont = wb.createFont();
            subtitleFont.setBold(true);
            subtitleFont.setFontHeightInPoints((short) 10);
            subtitleFont.setColor(dark);
            subtitleFont.setFontName("Calibri");
            subtitleStyle.setFont(subtitleFont);

            XSSFCellStyle infoStyle = wb.createCellStyle();
            XSSFFont infoFont = wb.createFont();
            infoFont.setFontHeightInPoints((short) 9);
            infoFont.setColor(grey);
            infoFont.setFontName("Calibri");
            infoStyle.setFont(infoFont);

            XSSFCellStyle headerStyle = wb.createCellStyle();
            XSSFFont headerFont = wb.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 10);
            headerFont.setColor(white);
            headerFont.setFontName("Calibri");
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(navy);
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setWrapText(true);
            thinBorders(headerStyle, navy);

            CellStyle bodyStyle = bodyStyle(wb, infoFont, borderColor, null);
            CellStyle bodyAltStyle = bodyStyle(wb, infoFont, borderColor, band);

            XSSFCellStyle footerStyle = wb.createCellStyle();
            XSSFFont footerFont = wb.createFont();
            footerFont.setBold(true);
            footerFont.setFontHeightInPoints((short) 10);
            footerFont.setColor(navy);
            footerFont.setFontName("Calibri");
            footerStyle.setFont(footerFont);
            footerStyle.setFillForegroundColor(light);
            footerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            footerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            footerStyle.setWrapText(true);
            thinBorders(footerStyle, borderColor);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx);
            titleRow.setHeightInPoints(24);
            setCell(titleRow, 0, table.getTitle(), titleStyle);
            merge(sheet, rowIdx, cols);
            rowIdx++;

            if (notBlank(table.getSubtitle())) {
                Row subRow = sheet.createRow(rowIdx);
                subRow.setHeightInPoints(17);
                setCell(subRow, 0, table.getSubtitle(), subtitleStyle);
                merge(sheet, rowIdx, cols);
                rowIdx++;
            }
            if (table.getInfoLines() != null) {
                for (String line : table.getInfoLines()) {
                    if (notBlank(line)) {
                        Row infoRow = sheet.createRow(rowIdx++);
                        infoRow.setHeightInPoints(14);
                        setCell(infoRow, 0, line, infoStyle);
                        merge(sheet, rowIdx - 1, cols);
                    }
                }
            }
            rowIdx++; // spacer

            int headerIdx = rowIdx;
            Row header = sheet.createRow(rowIdx++);
            header.setHeightInPoints(32);
            for (int c = 0; c < cols; c++) {
                String text = c < table.getColumns().size() && table.getColumns().get(c) != null ? table.getColumns().get(c) : "";
                setCell(header, c, text, headerStyle);
            }

            List<List<String>> rows = table.getRows();
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(rowIdx++);
                List<String> values = rows.get(r);
                int longest = 0;
                for (int c = 0; c < cols; c++) {
                    String text = c < values.size() && values.get(c) != null ? values.get(c) : "";
                    longest = Math.max(longest, text.length());
                    setCell(row, c, text, r % 2 == 1 ? bodyAltStyle : bodyStyle);
                }
                if (longest > 70) {
                    row.setHeightInPoints(Math.min(120f, 15f * ((longest / 70) + 1)));
                }
            }

            if (table.getFooterRows() != null && !table.getFooterRows().isEmpty()) {
                rowIdx++; // spacer
                for (List<String> footerRow : table.getFooterRows()) {
                    StringBuilder sb = new StringBuilder();
                    for (String part : footerRow) {
                        if (notBlank(part)) {
                            if (sb.length() > 0) {
                                sb.append("     ");
                            }
                            sb.append(part);
                        }
                    }
                    if (sb.length() == 0) {
                        continue;
                    }
                    Row fr = sheet.createRow(rowIdx);
                    fr.setHeightInPoints(20);
                    setCell(fr, 0, sb.toString(), footerStyle);
                    merge(sheet, rowIdx, cols);
                    rowIdx++;
                }
            }

            // Column widths based on the longest content per column.
            for (int c = 0; c < cols; c++) {
                String colName = c < table.getColumns().size() && table.getColumns().get(c) != null ? table.getColumns().get(c) : "";
                int maxLen = colName.length();
                int limit = Math.min(rows.size(), 200);
                for (int r = 0; r < limit; r++) {
                    List<String> values = rows.get(r);
                    if (c < values.size() && values.get(c) != null) {
                        maxLen = Math.max(maxLen, values.get(c).length());
                    }
                }
                int width = Math.max(11, Math.min(48, maxLen + 3));
                if (table.isWideText() && (colName.contains("Remarks") || colName.contains("Venue") || colName.contains("Trainer"))) {
                    width = Math.min(60, Math.max(width, 34));
                }
                sheet.setColumnWidth(c, width * 256);
            }

            sheet.createFreezePane(0, headerIdx + 1);
            if (!rows.isEmpty()) {
                sheet.setAutoFilter(new CellRangeAddress(headerIdx, headerIdx + rows.size(), 0, cols - 1));
            }

            PrintSetup printSetup = sheet.getPrintSetup();
            printSetup.setLandscape(cols >= 6);
            sheet.setFitToPage(true);
            printSetup.setFitWidth((short) 1);
            printSetup.setFitHeight((short) 0);
            printSetup.setPaperSize(PrintSetup.A4_PAPERSIZE);
            sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.LeftMargin, 0.3);
            sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.RightMargin, 0.3);
            sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.TopMargin, 0.4);
            sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.BottomMargin, 0.4);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not generate Excel report", ex);
        }
    }

    private static CellStyle bodyStyle(XSSFWorkbook wb, XSSFFont font, XSSFColor borderColor, XSSFColor fill) {
        XSSFCellStyle style = wb.createCellStyle();
        style.setFont(font);
        style.setWrapText(true);
        style.setVerticalAlignment(VerticalAlignment.TOP);
        style.setAlignment(HorizontalAlignment.LEFT);
        if (fill != null) {
            style.setFillForegroundColor(fill);
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        thinBorders(style, borderColor);
        return style;
    }

    private static void thinBorders(CellStyle style, XSSFColor color) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        if (style instanceof XSSFCellStyle x) {
            x.setTopBorderColor(color);
            x.setBottomBorderColor(color);
            x.setLeftBorderColor(color);
            x.setRightBorderColor(color);
        }
    }

    private static void setCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private static void merge(XSSFSheet sheet, int rowIdx, int cols) {
        if (cols > 1) {
            sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, cols - 1));
        }
    }

    private static String safeSheetName(String name) {
        String s = name == null || name.isBlank() ? "Report" : name.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (s.isEmpty()) {
            s = "Report";
        }
        return s.length() > 31 ? s.substring(0, 31) : s;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
