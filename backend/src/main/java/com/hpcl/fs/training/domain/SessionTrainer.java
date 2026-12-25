package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * A trainer of a session. It can be an employee picked through Employee Search
 * (employeeNo filled) or a free-typed name (employeeNo null). A session can have many trainers.
 */
@Entity
@Table(name = "FS_SESSION_TRAINER")
public class SessionTrainer {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "SESSION_ID", nullable = false)
    private TrainingSession session;

    @Column(name = "TRAINER_NAME", length = 160, nullable = false)
    private String trainerName;

    @Column(name = "EMPLOYEE_NO", length = 8)
    private String employeeNo;

    @Column(name = "SORT_ORDER", nullable = false)
    private int sortOrder;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
    }

    public static SessionTrainer of(TrainingSession session, String name, String employeeNo, int order) {
        SessionTrainer t = new SessionTrainer();
        t.session = session;
        t.trainerName = name;
        t.employeeNo = employeeNo;
        t.sortOrder = order;
        return t;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public TrainingSession getSession() { return session; }
    public void setSession(TrainingSession session) { this.session = session; }
    public String getTrainerName() { return trainerName; }
    public void setTrainerName(String trainerName) { this.trainerName = trainerName; }
    public String getEmployeeNo() { return employeeNo; }
    public void setEmployeeNo(String employeeNo) { this.employeeNo = employeeNo; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
