package com.hpcl.fs.training.service.report;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Date/time formatting shared by all reports and UI-facing payloads. */
public final class Formats {
    private Formats() {
    }

    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm", Locale.ENGLISH);
    public static final DateTimeFormatter ISO_FILE = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ENGLISH);

    public static String date(LocalDate d) {
        return d == null ? "" : DATE.format(d);
    }

    public static String dateTime(LocalDateTime d) {
        return d == null ? "" : DATE_TIME.format(d);
    }

    public static String fileDate(LocalDate d) {
        return d == null ? "" : ISO_FILE.format(d);
    }

    public static String fixed(double value) {
        return String.format(Locale.ENGLISH, "%.2f", value);
    }

    public static String fixed1(double value) {
        return String.format(Locale.ENGLISH, "%.1f", value);
    }
}
