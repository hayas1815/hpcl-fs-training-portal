package com.hpcl.fs.training.service.report;

import java.util.ArrayList;
import java.util.List;

/**
 * Database-agnostic table used as the single source for on-screen preview,
 * Excel export and PDF export of every report.
 */
public class ReportTable {

    private String title = "";
    private String subtitle = "";
    private List<String> infoLines = new ArrayList<>();
    private List<String> columns = new ArrayList<>();
    private List<List<String>> rows = new ArrayList<>();
    private List<List<String>> footerRows = new ArrayList<>();
    private String fileBaseName = "report";
    private String sheetName = "Report";
    /** Hint for the PDF writer: columns whose content is long text get more width. */
    private boolean wideText = false;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSubtitle() { return subtitle; }
    public void setSubtitle(String subtitle) { this.subtitle = subtitle; }
    public List<String> getInfoLines() { return infoLines; }
    public void setInfoLines(List<String> infoLines) { this.infoLines = infoLines; }
    public List<String> getColumns() { return columns; }
    public void setColumns(List<String> columns) { this.columns = columns; }
    public List<List<String>> getRows() { return rows; }
    public void setRows(List<List<String>> rows) { this.rows = rows; }
    public List<List<String>> getFooterRows() { return footerRows; }
    public void setFooterRows(List<List<String>> footerRows) { this.footerRows = footerRows; }
    public String getFileBaseName() { return fileBaseName; }
    public void setFileBaseName(String fileBaseName) { this.fileBaseName = fileBaseName; }
    public String getSheetName() { return sheetName; }
    public void setSheetName(String sheetName) { this.sheetName = sheetName; }
    public boolean isWideText() { return wideText; }
    public void setWideText(boolean wideText) { this.wideText = wideText; }

    public int getColumnCount() {
        return columns == null ? 0 : columns.size();
    }

    public int getRowCount() {
        return rows == null ? 0 : rows.size();
    }

    public ReportTable title(String value) {
        this.title = value;
        return this;
    }

    public ReportTable subtitle(String value) {
        this.subtitle = value;
        return this;
    }

    public ReportTable info(String line) {
        this.infoLines.add(line);
        return this;
    }

    public ReportTable columns(String... names) {
        this.columns = new ArrayList<>(List.of(names));
        return this;
    }

    public ReportTable row(String... cells) {
        this.rows.add(new ArrayList<>(List.of(cells)));
        return this;
    }

    public ReportTable footer(String... cells) {
        this.footerRows.add(new ArrayList<>(List.of(cells)));
        return this;
    }

    public ReportTable file(String baseName, String sheet) {
        this.fileBaseName = baseName;
        this.sheetName = sheet;
        return this;
    }

    public ReportTable wideText(boolean value) {
        this.wideText = value;
        return this;
    }
}
