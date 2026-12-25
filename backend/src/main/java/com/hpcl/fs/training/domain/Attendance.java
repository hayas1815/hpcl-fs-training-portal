package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

@Entity
@Table(name = "FS_ATTENDANCE", uniqueConstraints = {
        @UniqueConstraint(name = "UK_FS_ATT_SESSION_EMP", columnNames = {"SESSION_ID", "EMPLOYEE_ID"})
})
public class Attendance {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "SESSION_ID", nullable = false)
    private TrainingSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "EMPLOYEE_ID", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "ATT_STATUS", length = 30, nullable = false)
    private AttendanceStatus status = AttendanceStatus.AWAITING_ASSESSMENT;

    @Column(name = "SCORE")
    private Integer score;

    @Column(name = "TOTAL_QUESTIONS")
    private Integer totalQuestions;

    @Column(name = "ATTEMPTED_AT")
    private LocalDateTime attemptedAt;

    @Column(name = "ADDED_AT", nullable = false)
    private LocalDateTime addedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
        if (addedAt == null) {
            addedAt = LocalDateTime.now();
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public TrainingSession getSession() { return session; }
    public void setSession(TrainingSession session) { this.session = session; }
    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee employee) { this.employee = employee; }
    public AttendanceStatus getStatus() { return status; }
    public void setStatus(AttendanceStatus status) { this.status = status; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public Integer getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(Integer totalQuestions) { this.totalQuestions = totalQuestions; }
    public LocalDateTime getAttemptedAt() { return attemptedAt; }
    public void setAttemptedAt(LocalDateTime attemptedAt) { this.attemptedAt = attemptedAt; }
    public LocalDateTime getAddedAt() { return addedAt; }
    public void setAddedAt(LocalDateTime addedAt) { this.addedAt = addedAt; }
}
