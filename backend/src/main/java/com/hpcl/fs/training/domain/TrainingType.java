package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Master list of training programmes.
 * frequencyMonths is the auto-populated validity period (null = no defined frequency / "--").
 * recurringReport marks the four programmes that appear in the Pending List report.
 */
@Entity
@Table(name = "FS_TRAINING_TYPE")
public class TrainingType {

    public static final String OTHER_NAME = "Other training";

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @Column(name = "NAME", length = 200, nullable = false, unique = true)
    private String name;

    @Column(name = "FREQUENCY_MONTHS")
    private Integer frequencyMonths;

    @Column(name = "RECURRING_REPORT", nullable = false)
    private boolean recurringReport = false;

    /** Comma separated departments this programme applies to; null/blank means all departments. */
    @Column(name = "APPLICABLE_DEPARTMENTS", length = 500)
    private String applicableDepartments;

    @Column(name = "CUSTOM_TYPE", nullable = false)
    private boolean custom = false;

    @Column(name = "ACTIVE", nullable = false)
    private boolean active = true;

    /** Display order in dropdowns and master lists. */
    @Column(name = "SORT_ORDER", nullable = false)
    private int sortOrder;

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

    public boolean isOther() {
        return OTHER_NAME.equalsIgnoreCase(name);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getFrequencyMonths() { return frequencyMonths; }
    public void setFrequencyMonths(Integer frequencyMonths) { this.frequencyMonths = frequencyMonths; }
    public boolean isRecurringReport() { return recurringReport; }
    public void setRecurringReport(boolean recurringReport) { this.recurringReport = recurringReport; }
    public String getApplicableDepartments() { return applicableDepartments; }
    public void setApplicableDepartments(String applicableDepartments) { this.applicableDepartments = applicableDepartments; }
    public boolean isCustom() { return custom; }
    public void setCustom(boolean custom) { this.custom = custom; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
