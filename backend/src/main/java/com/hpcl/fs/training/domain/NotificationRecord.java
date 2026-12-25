package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "FS_NOTIFICATION_RECORD")
public class NotificationRecord {
    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @Column(name = "EMPLOYEE_NO", length = 8, nullable = false)
    private String employeeNo;

    @Column(name = "RECIPIENT_EMAIL", length = 120, nullable = false)
    private String recipientEmail;

    @Column(name = "SESSION_ID", length = 36)
    private String sessionId;

    @Column(name = "NOTIFICATION_TYPE", length = 30, nullable = false)
    private String notificationType;

    @Column(name = "SUBJECT", length = 200, nullable = false)
    private String subject;

    @Column(name = "DELIVERY_STATUS", length = 30, nullable = false)
    private String deliveryStatus = "PENDING";

    @Column(name = "ERROR_MESSAGE", length = 1000)
    private String errorMessage;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "DELIVERED_AT")
    private LocalDateTime deliveredAt;

    @PrePersist
    void prePersist() {
        if (id == null) id = Ids.newId();
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public String getId() { return id; }
    public String getEmployeeNo() { return employeeNo; }
    public void setEmployeeNo(String employeeNo) { this.employeeNo = employeeNo; }
    public String getRecipientEmail() { return recipientEmail; }
    public void setRecipientEmail(String recipientEmail) { this.recipientEmail = recipientEmail; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public void setDeliveryStatus(String deliveryStatus) { this.deliveryStatus = deliveryStatus; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(LocalDateTime deliveredAt) { this.deliveredAt = deliveredAt; }
}
