package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/** Training feedback: four 5-star ratings plus optional remarks. */
@Entity
@Table(name = "FS_FEEDBACK", uniqueConstraints = {
        @UniqueConstraint(name = "UK_FS_ATT_FEEDBACK", columnNames = {"ATTENDANCE_ID"})
})
public class Feedback {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ATTENDANCE_ID", nullable = false)
    private Attendance attendance;

    @Column(name = "TRAINER_RATING", nullable = false)
    private int trainerRating;

    @Column(name = "CONTENT_RATING", nullable = false)
    private int contentRating;

    @Column(name = "DURATION_RATING", nullable = false)
    private int durationRating;

    @Column(name = "FACILITY_RATING", nullable = false)
    private int facilityRating;

    @Column(name = "REMARKS", length = 2000)
    private String remarks;

    @Column(name = "SUBMITTED_AT", nullable = false)
    private LocalDateTime submittedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
        if (submittedAt == null) {
            submittedAt = LocalDateTime.now();
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Attendance getAttendance() { return attendance; }
    public void setAttendance(Attendance attendance) { this.attendance = attendance; }
    public int getTrainerRating() { return trainerRating; }
    public void setTrainerRating(int trainerRating) { this.trainerRating = trainerRating; }
    public int getContentRating() { return contentRating; }
    public void setContentRating(int contentRating) { this.contentRating = contentRating; }
    public int getDurationRating() { return durationRating; }
    public void setDurationRating(int durationRating) { this.durationRating = durationRating; }
    public int getFacilityRating() { return facilityRating; }
    public void setFacilityRating(int facilityRating) { this.facilityRating = facilityRating; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
}
