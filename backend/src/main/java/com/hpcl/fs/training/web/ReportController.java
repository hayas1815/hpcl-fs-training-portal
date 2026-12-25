package com.hpcl.fs.training.web;

import com.hpcl.fs.training.service.ReportService;
import com.hpcl.fs.training.service.report.ExcelReportWriter;
import com.hpcl.fs.training.service.report.PdfReportWriter;
import com.hpcl.fs.training.service.report.ReportTable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Locale;

/** The six reports required by the specification, each available as JSON preview, Excel (.xlsx) or PDF. */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;
    private final ExcelReportWriter excelReportWriter;
    private final PdfReportWriter pdfReportWriter;

    public ReportController(ReportService reportService, ExcelReportWriter excelReportWriter, PdfReportWriter pdfReportWriter) {
        this.reportService = reportService;
        this.excelReportWriter = excelReportWriter;
        this.pdfReportWriter = pdfReportWriter;
    }

    @GetMapping("/employee-training")
    public ResponseEntity<?> employeeTraining(
            @RequestParam String empNo,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.employeeWiseTrainingRecord(empNo, from, to), format);
    }

    @GetMapping("/training-records")
    public ResponseEntity<?> trainingRecords(
            @RequestParam String trainingTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.trainingNameWiseRecord(trainingTypeId, from, to), format);
    }

    @GetMapping("/pending")
    public ResponseEntity<?> pending(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOn,
            @RequestParam(required = false) String trainingTypeId,
            @RequestParam(required = false) String department,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.pendingList(asOn, trainingTypeId, department), format);
    }

    @GetMapping("/training-summary")
    public ResponseEntity<?> trainingSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.trainingSummary(from, to), format);
    }

    @GetMapping("/feedback-summary")
    public ResponseEntity<?> feedbackSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.feedbackSummary(from, to), format);
    }

    @GetMapping("/feedback-remarks")
    public ResponseEntity<?> feedbackRemarks(
            @RequestParam(required = false) String trainingTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.feedbackRemarks(trainingTypeId, from, to), format);
    }

    private ResponseEntity<?> respond(ReportTable table, String format) {
        String f = format == null ? "json" : format.trim().toLowerCase(Locale.ROOT);
        return switch (f) {
            case "json" -> ResponseEntity.ok(table);
            case "xlsx" -> download(table.getFileBaseName() + ".xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", excelReportWriter.write(table));
            case "pdf" -> download(table.getFileBaseName() + ".pdf", MediaType.APPLICATION_PDF_VALUE, pdfReportWriter.write(table));
            default -> throw ApiException.badRequest("Unsupported report format '" + format + "'. Use json, xlsx or pdf.");
        };
    }

    private ResponseEntity<ByteArrayResource> download(String filename, String contentType, byte[] bytes) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new ByteArrayResource(bytes));
    }
}
