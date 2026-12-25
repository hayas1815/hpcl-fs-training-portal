package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;


import java.time.LocalDateTime;

/** One online assessment attempt per attendee. Holds the 10 randomly picked question ids and answers. */
@Entity
@Table(name = "FS_ASSESSMENT_ATTEMPT")
public class AssessmentAttempt {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ATTENDANCE_ID", nullable = false)
    private Attendance attendance;

    @Column(name = "ATTEMPT_NUMBER", nullable = false)
    private int attemptNumber = 1;

    /** Comma separated question ids in the order shown to the participant. */
    @Column(name = "QUESTION_IDS", length = 1000, nullable = false)
    private String questionIds;

    /** Comma separated option letters (A-D or '-' when unanswered), aligned with questionIds. */
    @Column(name = "SELECTED_ANSWERS", length = 60)
    private String selectedAnswers;

    @Column(name = "SCORE")
    private Integer score;

    @Column(name = "PASSED")
    private Boolean passed;

    @Column(name = "STARTED_AT", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "SUBMITTED_AT")
    private LocalDateTime submittedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
        if (startedAt == null) {
            startedAt = LocalDateTime.now();
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Attendance getAttendance() { return attendance; }
    public void setAttendance(Attendance attendance) { this.attendance = attendance; }
    public int getAttemptNumber() { return attemptNumber; }
    public void setAttemptNumber(int attemptNumber) { this.attemptNumber = attemptNumber; }
    public String getQuestionIds() { return questionIds; }
    public void setQuestionIds(String questionIds) { this.questionIds = questionIds; }
    public String getSelectedAnswers() { return selectedAnswers; }
    public void setSelectedAnswers(String selectedAnswers) { this.selectedAnswers = selectedAnswers; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public Boolean getPassed() { return passed; }
    public void setPassed(Boolean passed) { this.passed = passed; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
}
