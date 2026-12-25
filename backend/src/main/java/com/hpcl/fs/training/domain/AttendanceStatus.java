package com.hpcl.fs.training.domain;

/** Attendance lifecycle: an attendee is PRESENT only after scoring at least 7/10 in the assessment. */
public enum AttendanceStatus {
    AWAITING_ASSESSMENT,
    PRESENT,
    ABSENT
}
