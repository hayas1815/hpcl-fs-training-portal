package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.TrainingType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fixed lists and rules taken directly from the F&S Training Application specification. */
public final class TrainingCatalog {
    private TrainingCatalog() {
    }

    public static final int QUESTIONS_PER_TEST = 10;
    public static final int PASS_MARK = 7;
    public static final int HOURS_PER_DAY = 8;

    /** Duration dropdown and the training hours each option represents (1 day = 8 hours). */
    public static final Map<String, Integer> DURATION_HOURS;

    static {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("1 hr", 1);
        m.put("2 hrs", 2);
        m.put("3 hrs", 3);
        m.put("4 hrs", 4);
        m.put("1 day", 8);
        m.put("2 days", 16);
        m.put("3 days", 24);
        m.put("4 days", 32);
        m.put("5 days", 40);
        DURATION_HOURS = java.util.Collections.unmodifiableMap(m);
    }

    public static final String OTHER_VENUE = "Other";

    public static final List<String> VENUES = List.of(
            "F&S Training Hall",
            "HR Training Hall",
            "Maintenance Training Hall",
            "OHC Training Hall",
            "Block B Training Hall",
            "Admin Building 3rd Floor Conference Hall",
            OTHER_VENUE);

    /**
     * Standard training programmes in the same order as the specification.
     * applicableDepartments = comma separated departments the programme applies to for the
     * frequency-based pending list (null means every department).
     */
    public record StandardType(String name, Integer frequencyMonths, boolean recurringReport,
                               String applicableDepartments) {
    }

    public static final List<StandardType> STANDARD_TYPES = List.of(
            new StandardType("F&S Induction Training – 5 days", null, false, null),
            new StandardType("Safety & Emergency Preparedness Training", 36, true, null),
            new StandardType("Work Permit Induction Training", null, false, null),
            new StandardType("Work Permit Refresher Training", 24, true,
                    "Operations,Maintenance,Technical Services,Projects & Engineering"),
            new StandardType("Safe handling of Chemicals Training", null, false, null),
            new StandardType("Scaffolding & Work at Height Training", null, false, null),
            new StandardType("Excavation Training", null, false, null),
            new StandardType("Defensive Driving Training", null, false, null),
            new StandardType("Confined Space Entry Training", null, false, null),
            new StandardType("Hot Work Safety Training", null, false, null),
            new StandardType("Material Handling & Crane Operation Training", null, false, null),
            new StandardType("Behavioral Safety Training", null, false, null),
            new StandardType("Safety Culture Training", null, false, null),
            new StandardType("ISO 45001 Introduction Training", null, false, null),
            new StandardType("ISO 45001 Internal Auditor Training", 36, true,
                    "Fire & Safety,HSE,Technical Services"),
            new StandardType("Refresher Training for F&S Employees", 24, true, "Fire & Safety"),
            new StandardType("New F&S Equipment Induction Training", null, false, null),
            new StandardType("Other training", null, false, null)
    );

    /** Name shown across the portal: the typed name for "Other training", otherwise the programme name. */
    public static String displayName(TrainingType type, String customTrainingName) {
        if (type.isOther() && customTrainingName != null && !customTrainingName.isBlank()) {
            return customTrainingName.trim();
        }
        return type.getName();
    }

    public static String frequencyLabel(Integer months) {
        if (months == null) {
            return "--";
        }
        if (months % 12 == 0) {
            int years = months / 12;
            return years + (years == 1 ? " year" : " years");
        }
        return months + (months == 1 ? " month" : " months");
    }
}
