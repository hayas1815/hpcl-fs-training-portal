package com.hpcl.fs.training.service.report;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.Chunk;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.List;

/** Writes a ReportTable as a branded, print-ready PDF (A4 portrait, landscape for wide reports). */
@Component
public class PdfReportWriter {

    private static final Color NAVY = new Color(11, 79, 156);
    private static final Color DARK = new Color(15, 23, 42);
    private static final Color RED = new Color(215, 25, 32);
    private static final Color GREY = new Color(100, 116, 139);
    private static final Color LIGHT = new Color(241, 245, 249);
    private static final Color BORDER = new Color(203, 213, 225);
    private static final Color BAND = new Color(248, 250, 252);
    private static final Color SLATE = new Color(51, 65, 85);

    public byte[] write(ReportTable table) {
        try {
            int cols = Math.max(1, table.getColumnCount());
            boolean landscape = cols > 6;
            Rectangle pageSize = landscape ? PageSize.A4.rotate() : PageSize.A4;
            Document document = new Document(pageSize, 26, 26, 30, 36);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new FooterEvent(table.getTitle()));
            document.open();

            // Brand strip
            Paragraph brand = new Paragraph("HINDUSTAN PETROLEUM CORPORATION LIMITED   |   FIRE & SAFETY DEPARTMENT   |   TRAINING MANAGEMENT",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, Font.NORMAL, RED));
            brand.setSpacingAfter(3f);
            document.add(brand);

            Paragraph title = new Paragraph(sanitize(table.getTitle()),
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, landscape ? 15f : 16f, Font.NORMAL, NAVY));
            title.setSpacingAfter(5f);
            document.add(title);

            // Red accent rule
            PdfPTable rule = new PdfPTable(1);
            rule.setWidthPercentage(100);
            PdfPCell ruleCell = new PdfPCell();
            ruleCell.setFixedHeight(2.5f);
            ruleCell.setBackgroundColor(RED);
            ruleCell.setBorder(Rectangle.NO_BORDER);
            rule.addCell(ruleCell);
            rule.setSpacingAfter(6f);
            document.add(rule);

            if (notBlank(table.getSubtitle())) {
                Paragraph sub = new Paragraph(sanitize(table.getSubtitle()),
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Font.NORMAL, DARK));
                sub.setSpacingBefore(3f);
                sub.setSpacingAfter(3f);
                document.add(sub);
            }
            if (table.getInfoLines() != null) {
                for (String info : table.getInfoLines()) {
                    if (notBlank(info)) {
                        Paragraph p = new Paragraph(sanitize(info), FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.NORMAL, SLATE));
                        p.setLeading(12f);
                        p.setSpacingAfter(1.5f);
                        document.add(p);
                    }
                }
            }

            PdfPTable pdf = new PdfPTable(cols);
            pdf.setWidthPercentage(100);
            pdf.setSpacingBefore(9f);
            pdf.setHeaderRows(1);
            pdf.setWidths(widths(table));

            float headerSize = cols > 12 ? 6.8f : cols > 8 ? 7.4f : 8.2f;
            float bodySize = cols > 12 ? 6.9f : cols > 8 ? 7.6f : 8.4f;

            // Header row
            for (int c = 0; c < cols; c++) {
                String col = c < table.getColumns().size() && table.getColumns().get(c) != null ? table.getColumns().get(c) : "";
                Phrase ph = new Phrase();
                ph.setLeading(headerSize + 2.2f);
                ph.add(new Chunk(sanitize(col), FontFactory.getFont(FontFactory.HELVETICA_BOLD, headerSize, Font.NORMAL, Color.WHITE)));
                PdfPCell h = new PdfPCell(ph);
                h.setBackgroundColor(NAVY);
                h.setPaddingTop(5f);
                h.setPaddingBottom(5f);
                h.setPaddingLeft(4f);
                h.setPaddingRight(4f);
                h.setHorizontalAlignment(Element.ALIGN_CENTER);
                h.setVerticalAlignment(Element.ALIGN_MIDDLE);
                h.setBorderColor(NAVY);
                pdf.addCell(h);
            }

            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, bodySize, Font.NORMAL, DARK);
            List<List<String>> rows = table.getRows();
            if (rows == null || rows.isEmpty()) {
                Phrase ph = new Phrase();
                ph.setLeading(bodySize + 3f);
                ph.add(new Chunk("No records found for the selected criteria.",
                        FontFactory.getFont(FontFactory.HELVETICA, 9f, Font.ITALIC, GREY)));
                PdfPCell empty = new PdfPCell(ph);
                empty.setColspan(cols);
                empty.setPadding(14f);
                empty.setHorizontalAlignment(Element.ALIGN_CENTER);
                empty.setBorderColor(BORDER);
                pdf.addCell(empty);
            } else {
                int idx = 0;
                for (List<String> row : rows) {
                    boolean shaded = idx % 2 == 1;
                    for (int c = 0; c < cols; c++) {
                        String value = c < row.size() && row.get(c) != null ? row.get(c) : "";
                        Phrase ph = new Phrase();
                        ph.setLeading(bodySize + 2.4f);
                        ph.add(new Chunk(sanitize(value), bodyFont));
                        PdfPCell cell = new PdfPCell(ph);
                        cell.setPaddingTop(3.5f);
                        cell.setPaddingBottom(3.5f);
                        cell.setPaddingLeft(4f);
                        cell.setPaddingRight(4f);
                        cell.setBorderColor(BORDER);
                        cell.setBorderWidth(0.5f);
                        cell.setVerticalAlignment(Element.ALIGN_TOP);
                        if (c == 0) {
                            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                        }
                        if (shaded) {
                            cell.setBackgroundColor(BAND);
                        }
                        pdf.addCell(cell);
                    }
                    idx++;
                }
            }

            if (table.getFooterRows() != null) {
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
                    Phrase ph = new Phrase();
                    ph.setLeading(11.5f);
                    ph.add(new Chunk(sanitize(sb.toString()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.2f, Font.NORMAL, NAVY)));
                    PdfPCell f = new PdfPCell(ph);
                    f.setColspan(cols);
                    f.setBackgroundColor(LIGHT);
                    f.setBorderColor(BORDER);
                    f.setBorderWidth(0.5f);
                    f.setPaddingTop(6f);
                    f.setPaddingBottom(6f);
                    f.setPaddingLeft(7f);
                    f.setPaddingRight(7f);
                    pdf.addCell(f);
                }
            }
            document.add(pdf);

            Paragraph note = new Paragraph("Generated on " + Formats.dateTime(LocalDateTime.now())
                    + " by HPCL F&S Training Portal. This is a system-generated report.",
                    FontFactory.getFont(FontFactory.HELVETICA, 7.2f, Font.ITALIC, GREY));
            note.setSpacingBefore(9f);
            document.add(note);

            document.close();
            return out.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Could not generate PDF report", ex);
        }
    }

    /** Relative column widths: longer content / headers get more space. */
    private static float[] widths(ReportTable table) {
        int cols = Math.max(1, table.getColumnCount());
        float[] raw = new float[cols];
        List<List<String>> rows = table.getRows() == null ? List.of() : table.getRows();
        int limit = Math.min(rows.size(), 150);
        for (int c = 0; c < cols; c++) {
            String header = c < table.getColumns().size() && table.getColumns().get(c) != null ? table.getColumns().get(c) : "";
            int max = Math.max(7, Math.min(44, header.length()));
            for (int r = 0; r < limit; r++) {
                List<String> row = rows.get(r);
                if (c < row.size() && row.get(c) != null) {
                    max = Math.max(max, Math.min(58, row.get(c).length()));
                }
            }
            raw[c] = Math.max(6f, Math.min(44f, max));
        }
        float sum = 0;
        for (float w : raw) {
            sum += w;
        }
        float minShare = cols > 12 ? 4.2f : cols > 8 ? 5.5f : 7.0f;
        float[] result = new float[cols];
        for (int c = 0; c < cols; c++) {
            result[c] = Math.max(minShare, raw[c] * 100f / sum);
        }
        sum = 0;
        for (float w : result) {
            sum += w;
        }
        for (int c = 0; c < cols; c++) {
            result[c] = result[c] * 100f / sum;
        }
        return result;
    }

    static String sanitize(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\u2013', '\u2014', '\u2212' -> sb.append('-');
                case '\u2018', '\u2019' -> sb.append('\'');
                case '\u201C', '\u201D' -> sb.append('"');
                case '\u2026' -> sb.append("...");
                case '\u00A0' -> sb.append(' ');
                case '\t', '\n', '\r' -> sb.append(' ');
                case '\u20B9' -> sb.append("Rs.");
                default -> {
                    if (ch >= 32 && ch <= 255) {
                        sb.append(ch);
                    } else {
                        sb.append('?');
                    }
                }
            }
        }
        return sb.toString();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    /** Footer on every page: report title on the left, page number on the right. */
    private static class FooterEvent extends PdfPageEventHelper {
        private final String title;

        FooterEvent(String title) {
            this.title = title;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            try {
                PdfContentByte cb = writer.getDirectContent();
                cb.setColorStroke(BORDER);
                cb.setLineWidth(0.5f);
                float y = document.bottom() - 13f;
                cb.moveTo(document.left(), y);
                cb.lineTo(document.right(), y);
                cb.stroke();
                Font f = FontFactory.getFont(FontFactory.HELVETICA, 7f, Font.NORMAL, GREY);
                ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                        new Phrase("HPCL  |  F&S Training Portal  |  " + sanitize(title), f),
                        document.left(), y - 9f, 0);
                ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                        new Phrase("Page " + writer.getPageNumber(), f),
                        document.right(), y - 9f, 0);
            } catch (Exception ignored) {
                // Footer failure must never break report generation.
            }
        }
    }
}
