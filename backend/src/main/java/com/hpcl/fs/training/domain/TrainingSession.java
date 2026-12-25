package com.hpcl.fs.training.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** One scheduled / conducted training programme. */
@Entity
@Table(name = "FS_TRAINING_SESSION")
public class TrainingSession {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @Column(name = "SESSION_CODE", length = 30, nullable = false, unique = true)
    private String sessionCode;

    /** Opaque token used in the participant link (/participant/{token}). */
    @Column(name = "ACCESS_TOKEN", length = 64, nullable = false, unique = true)
    private String accessToken;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "TRAINING_TYPE_ID", nullable = false)
    private TrainingType trainingType;

    /** Typed name when the Training Name selected is "Other training". */
    @Column(name = "CUSTOM_TRAINING_NAME", length = 160)
    private String customTrainingName;

    @Column(name = "DATE_FROM", nullable = false)
    private LocalDate dateFrom;

    @Column(name = "DATE_TO", nullable = false)
    private LocalDate dateTo;

    @Column(name = "DURATION_CODE", length = 20, nullable = false)
    private String duration;

    @Column(name = "TRAINING_HOURS", nullable = false)
    private int trainingHours;

    @Column(name = "VENUE", length = 160, nullable = false)
    private String venue;

    @Column(name = "ASSESSMENT_OPEN", nullable = false)
    private boolean assessmentOpen = true;

    @Column(name = "CREATED_BY", length = 60)
    private String createdBy;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<SessionTrainer> trainers = new ArrayList<>();

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void replaceTrainers(List<SessionTrainer> newTrainers) {
        trainers.clear();
        for (SessionTrainer t : newTrainers) {
            t.setSession(this);
            trainers.add(t);
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSessionCode() { return sessionCode; }
    public void setSessionCode(String sessionCode) { this.sessionCode = sessionCode; }
    public String getAccessToken() { return accessToken; }
    public void setAccessToken(String accessToken) { this.accessToken = accessToken; }
    public TrainingType getTrainingType() { return trainingType; }
    public void setTrainingType(TrainingType trainingType) { this.trainingType = trainingType; }
    public String getCustomTrainingName() { return customTrainingName; }
    public void setCustomTrainingName(String customTrainingName) { this.customTrainingName = customTrainingName; }
    public LocalDate getDateFrom() { return dateFrom; }
    public void setDateFrom(LocalDate dateFrom) { this.dateFrom = dateFrom; }
    public LocalDate getDateTo() { return dateTo; }
    public void setDateTo(LocalDate dateTo) { this.dateTo = dateTo; }
    public String getDuration() { return duration; }
    public void setDuration(String duration) { this.duration = duration; }
    public int getTrainingHours() { return trainingHours; }
    public void setTrainingHours(int trainingHours) { this.trainingHours = trainingHours; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public boolean isAssessmentOpen() { return assessmentOpen; }
    public void setAssessmentOpen(boolean assessmentOpen) { this.assessmentOpen = assessmentOpen; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public List<SessionTrainer> getTrainers() { return trainers; }
}
