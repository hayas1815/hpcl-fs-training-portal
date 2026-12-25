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

/** Multiple-choice question (4 options) belonging to a training's question bank. */
@Entity
@Table(name = "FS_QUESTION")
public class Question {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "TRAINING_TYPE_ID", nullable = false)
    private TrainingType trainingType;

    @Column(name = "QUESTION_TEXT", length = 1000, nullable = false)
    private String questionText;

    @Column(name = "OPTION_A", length = 500, nullable = false)
    private String optionA;

    @Column(name = "OPTION_B", length = 500, nullable = false)
    private String optionB;

    @Column(name = "OPTION_C", length = 500, nullable = false)
    private String optionC;

    @Column(name = "OPTION_D", length = 500, nullable = false)
    private String optionD;

    /** One of A, B, C, D. */
    @Column(name = "CORRECT_OPTION", length = 1, nullable = false)
    private String correctOption;

    @Column(name = "ACTIVE", nullable = false)
    private boolean active = true;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public String optionByLetter(String letter) {
        if (letter == null) {
            return null;
        }
        return switch (letter.trim().toUpperCase()) {
            case "A" -> optionA;
            case "B" -> optionB;
            case "C" -> optionC;
            case "D" -> optionD;
            default -> null;
        };
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public TrainingType getTrainingType() { return trainingType; }
    public void setTrainingType(TrainingType trainingType) { this.trainingType = trainingType; }
    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }
    public String getOptionA() { return optionA; }
    public void setOptionA(String optionA) { this.optionA = optionA; }
    public String getOptionB() { return optionB; }
    public void setOptionB(String optionB) { this.optionB = optionB; }
    public String getOptionC() { return optionC; }
    public void setOptionC(String optionC) { this.optionC = optionC; }
    public String getOptionD() { return optionD; }
    public void setOptionD(String optionD) { this.optionD = optionD; }
    public String getCorrectOption() { return correctOption; }
    public void setCorrectOption(String correctOption) { this.correctOption = correctOption; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
