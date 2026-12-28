package com.hpcl.fs.training.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** One recorded action performed in the portal, with optional recovery data for undo. */
@Entity
@Table(name = "FS_AUDIT_LOG")
public class AuditLog {

    @Id
    @Column(name = "ID", length = 36)
    private String id;

    @Column(name = "OCCURRED_AT", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "ACTOR", length = 80, nullable = false)
    private String actor;

    @Column(name = "ACTION", length = 60, nullable = false)
    private String action;

    @Column(name = "CATEGORY", length = 30, nullable = false)
    private String category;

    @Column(name = "ENTITY_TYPE", length = 40)
    private String entityType;

    @Column(name = "ENTITY_ID", length = 64)
    private String entityId;

    @Column(name = "ENTITY_LABEL", length = 255)
    private String entityLabel;

    @Column(name = "SUMMARY", length = 1000, nullable = false)
    private String summary;

    @Lob
    @Column(name = "DETAILS_JSON")
    private String detailsJson;

    @Column(name = "UNDOABLE", nullable = false)
    private boolean undoable;

    @Column(name = "UNDO_TYPE", length = 50)
    private String undoType;

    @Lob
    @Column(name = "UNDO_PAYLOAD_JSON")
    private String undoPayloadJson;

    @Column(name = "UNDONE", nullable = false)
    private boolean undone;

    @Column(name = "UNDONE_AT")
    private LocalDateTime undoneAt;

    @Column(name = "UNDONE_BY", length = 80)
    private String undoneBy;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.newId();
        }
        if (occurredAt == null) {
            occurredAt = LocalDateTime.now();
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }
    public String getActor() { return actor; }
    public void setActor(String actor) { this.actor = actor; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public String getEntityId() { return entityId; }
    public void setEntityId(String entityId) { this.entityId = entityId; }
    public String getEntityLabel() { return entityLabel; }
    public void setEntityLabel(String entityLabel) { this.entityLabel = entityLabel; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getDetailsJson() { return detailsJson; }
    public void setDetailsJson(String detailsJson) { this.detailsJson = detailsJson; }
    public boolean isUndoable() { return undoable; }
    public void setUndoable(boolean undoable) { this.undoable = undoable; }
    public String getUndoType() { return undoType; }
    public void setUndoType(String undoType) { this.undoType = undoType; }
    public String getUndoPayloadJson() { return undoPayloadJson; }
    public void setUndoPayloadJson(String undoPayloadJson) { this.undoPayloadJson = undoPayloadJson; }
    public boolean isUndone() { return undone; }
    public void setUndone(boolean undone) { this.undone = undone; }
    public LocalDateTime getUndoneAt() { return undoneAt; }
    public void setUndoneAt(LocalDateTime undoneAt) { this.undoneAt = undoneAt; }
    public String getUndoneBy() { return undoneBy; }
    public void setUndoneBy(String undoneBy) { this.undoneBy = undoneBy; }
}
