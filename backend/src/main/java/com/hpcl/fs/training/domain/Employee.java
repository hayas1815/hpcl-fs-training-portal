package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** Employee master - every other screen auto-populates from this table using the 8-digit employee number. */
@Entity
@Table(name = "FS_EMPLOYEE")
public class Employee {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @Column(name = "EMP_NO", length = 8, nullable = false, unique = true)
    private String empNo;

    @Column(name = "EMP_NAME", length = 120, nullable = false)
    private String name;

    @Column(name = "GRADE", length = 10, nullable = false)
    private String grade;

    @Column(name = "DESIGNATION", length = 120, nullable = false)
    private String designation;

    @Column(name = "DEPARTMENT", length = 100, nullable = false)
    private String department;

    @Column(name = "SECTION", length = 100, nullable = false)
    private String section;

    @Column(name = "GENDER", length = 10, nullable = false)
    private String gender;

    @Column(name = "EMAIL", length = 120, nullable = false)
    private String email;

    @Column(name = "RO_NAME", length = 120)
    private String roName;

    @Column(name = "RO_EMAIL", length = 120)
    private String roEmail;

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

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEmpNo() { return empNo; }
    public void setEmpNo(String empNo) { this.empNo = empNo; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getSection() { return section; }
    public void setSection(String section) { this.section = section; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getRoName() { return roName; }
    public void setRoName(String roName) { this.roName = roName; }
    public String getRoEmail() { return roEmail; }
    public void setRoEmail(String roEmail) { this.roEmail = roEmail; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
